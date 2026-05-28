package io.errly.backend.application.usecase.ingestion;

import io.errly.backend.application.service.BodyMaskingService;
import io.errly.backend.application.usecase.alert.SendNewErrorAlertUseCase;
import io.errly.backend.application.usecase.alert.SendResolvedReturnedAlertUseCase;
import io.errly.backend.boundaries.IngestErrorRequest;
import io.errly.backend.application.usecase.alert.SendSpikeAlertUseCase;
import io.errly.backend.application.usecase.subscription.EnforceSubscriptionLimitUseCase;
import io.errly.backend.domain.ErrorRule;
import io.errly.backend.domain.ErrorRuleStatus;
import io.errly.backend.domain.ErrorAnalysisResult;
import io.errly.backend.domain.port.ErrorRuleRepositoryPort;
import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.Plan;
import io.errly.backend.domain.PlanLimits;
import io.errly.backend.domain.Subscription;
import io.errly.backend.domain.port.ErrorDocumentBodyPort;
import io.errly.backend.domain.port.ErrorDocumentRepositoryPort;
import io.errly.backend.domain.port.LlmServicePort;
import io.errly.backend.domain.port.SubscriptionRepositoryPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Component
public class IngestErrorUseCase {

    private static final Logger log = LoggerFactory.getLogger(IngestErrorUseCase.class);

    private static final int BODY_WINDOW_SIZE = 5;
    private static final Duration RECENT_WINDOW = Duration.ofMinutes(5);
    private static final int MAX_BODY_SIZE = 10_240;

    private final ErrorDocumentRepositoryPort errorRepo;
    private final LlmServicePort llmService;
    private final ErrorDocumentBodyPort bodyPort;
    private final EnforceSubscriptionLimitUseCase enforceSubscriptionLimit;
    private final SendNewErrorAlertUseCase sendNewErrorAlert;
    private final SendSpikeAlertUseCase sendSpikeAlert;
    private final TaskExecutor taskExecutor;
    private final BodyMaskingService bodyMaskingService;
    private final ErrorRuleRepositoryPort errorRuleRepo;
    private final SendResolvedReturnedAlertUseCase sendResolvedReturnedAlert;
    private final SubscriptionRepositoryPort subscriptionRepo;

    public IngestErrorUseCase(ErrorDocumentRepositoryPort errorRepo,
                              LlmServicePort llmService,
                              ErrorDocumentBodyPort bodyPort,
                              EnforceSubscriptionLimitUseCase enforceSubscriptionLimit,
                              SendNewErrorAlertUseCase sendNewErrorAlert,
                              SendSpikeAlertUseCase sendSpikeAlert,
                              @Qualifier("errlyTaskExecutor") TaskExecutor taskExecutor,
                              BodyMaskingService bodyMaskingService,
                              ErrorRuleRepositoryPort errorRuleRepo,
                              SendResolvedReturnedAlertUseCase sendResolvedReturnedAlert,
                              SubscriptionRepositoryPort subscriptionRepo) {
        this.errorRepo = errorRepo;
        this.llmService = llmService;
        this.bodyPort = bodyPort;
        this.enforceSubscriptionLimit = enforceSubscriptionLimit;
        this.sendNewErrorAlert = sendNewErrorAlert;
        this.sendSpikeAlert = sendSpikeAlert;
        this.taskExecutor = taskExecutor;
        this.bodyMaskingService = bodyMaskingService;
        this.errorRuleRepo = errorRuleRepo;
        this.sendResolvedReturnedAlert = sendResolvedReturnedAlert;
        this.subscriptionRepo = subscriptionRepo;
    }

    public record Input(String projectId, String userId, Plan plan, IngestErrorRequest payload) {}
    public record Output(ErrorDocument document) {}

    public Output execute(Input input) {
        enforceSubscriptionLimit.execute(new EnforceSubscriptionLimitUseCase.Input(input.userId()));

        IngestErrorRequest payload = input.payload();

        Object rawUri = payload.request() != null ? payload.request().get("endpoint") : null;
        String reqUri = rawUri instanceof String s ? s : "";

        Optional<ErrorRule> ruleOpt = errorRuleRepo.findBySignature(input.projectId(), payload.exceptionClass(), reqUri);
        boolean resolvedReturned = ruleOpt.map(r -> r.getStatus() == ErrorRuleStatus.RESOLVED).orElse(false);
        if (ruleOpt.isPresent()) {
            ErrorRule rule = ruleOpt.get();
            if (rule.getStatus() == ErrorRuleStatus.IGNORED) {
                log.debug("INGEST discarded: IGNORED rule projectId={} class={}", input.projectId(), payload.exceptionClass());
                return new Output(null);
            }
            if (resolvedReturned) {
                log.debug("INGEST resolved error returned: projectId={} class={}", input.projectId(), payload.exceptionClass());
                errorRuleRepo.deleteById(rule.getId());
            }
        }

        String topClass  = payload.topClass();
        String topMethod = payload.topMethod();
        int    topLine   = payload.topLine();

        Map<String, Object> requestMap = payload.request();
        String outboundBody = bodyMaskingService.mask(truncate(requestMap != null ? (String) requestMap.get("outboundBody") : null));
        String inboundBody  = bodyMaskingService.mask(truncate(requestMap != null ? (String) requestMap.get("inboundBody")  : null));

        Optional<ErrorDocument> existing = errorRepo.findByProjectIdAndTopClassAndTopMethodAndTopLine(
                input.projectId(), topClass, topMethod, topLine);

        if (existing.isPresent()) {
            ErrorDocument doc = existing.get();
            log.debug("INGEST deduplicated: docId={} count={}", doc.getId(), doc.getCount() + 1);
            doc.setCount(doc.getCount() + 1);
            doc.setLastSeenAt(Instant.now());
            doc.setExpiresAt(computeExpiresAt(input.plan(), doc.getLastSeenAt()));
            updateRecentHits(doc);
            if (payload.request() != null) {
                doc.setRequest(payload.request());
            }
            errorRepo.save(doc);

            if (input.plan() != Plan.FREE && doc.getRecentHits() >= 5) {
                log.debug("INGEST spike alert triggered: docId={} recentHits={}", doc.getId(), doc.getRecentHits());
                sendSpikeAlert.execute(new SendSpikeAlertUseCase.Input(input.projectId(), doc));
            } else {
                log.debug("INGEST spike alert skipped: plan={} recentHits={}", input.plan(), doc.getRecentHits());
            }

            if (outboundBody != null) {
                bodyPort.pushOutboundBody(doc.getId(), outboundBody);
            }
            if (inboundBody != null) {
                bodyPort.pushInboundBody(doc.getId(), inboundBody);
            }

            if (outboundBody != null || inboundBody != null) {
                triggerBodyPatternAnalysisIfNeeded(doc.getId(), doc);
            }

            if (resolvedReturned && input.plan() != Plan.FREE) {
                sendResolvedReturnedAlert.execute(new SendResolvedReturnedAlertUseCase.Input(input.projectId(), doc));
            }

            return new Output(doc);
        }

        // new document path
        ErrorDocument doc = new ErrorDocument();
        doc.setProjectId(input.projectId());
        doc.setExceptionClass(payload.exceptionClass());
        doc.setMessage(payload.message());
        doc.setStacktrace(payload.stacktrace());
        doc.setTopClass(topClass);
        doc.setTopMethod(topMethod);
        doc.setTopLine(topLine);
        doc.setFirstSeenAt(Instant.now());
        doc.setLastSeenAt(Instant.now());
        doc.setExpiresAt(computeExpiresAt(input.plan(), Instant.now()));
        doc.setRecentHits(1);
        doc.setRecentWindowStart(Instant.now());

        if (payload.request() != null) {
            doc.setRequest(payload.request());
        }
        if (payload.jvm() != null) {
            doc.setJvm(payload.jvm());
        }
        if (outboundBody != null) {
            List<String> bodies = new ArrayList<>(doc.getOutboundRequestBodies());
            bodies.add(outboundBody);
            doc.setOutboundRequestBodies(bodies);
        }
        if (inboundBody != null) {
            List<String> bodies = new ArrayList<>(doc.getInboundRequestBodies());
            bodies.add(inboundBody);
            doc.setInboundRequestBodies(bodies);
        }

        ErrorDocument saved = errorRepo.save(doc);
        log.debug("INGEST new error saved: docId={} class={}", saved.getId(), saved.getExceptionClass());
        ErrorAnalysisResult analysis;
        analysis = analyzeWithPlanQuota(input, saved);
        applyAnalysis(saved, analysis);
        ErrorDocument finalSaved = errorRepo.save(saved);

        log.debug("INGEST new error alert triggered: docId={} plan={}", finalSaved.getId(), input.plan());
        sendNewErrorAlert.execute(new SendNewErrorAlertUseCase.Input(input.projectId(), finalSaved));

        if (resolvedReturned && input.plan() != Plan.FREE) {
            sendResolvedReturnedAlert.execute(new SendResolvedReturnedAlertUseCase.Input(input.projectId(), finalSaved));
        }

        return new Output(finalSaved);
    }

    private void applyAnalysis(ErrorDocument document, ErrorAnalysisResult analysis) {
        document.setAnalysisStatus(analysis.status());
        document.setAnalysisCategory(analysis.category());
        document.setAnalysisExplanation(analysis.explanation());
        document.setAnalysisInvestigationPrompt(analysis.investigationPrompt());
        document.setClientInputLikelyCause(analysis.clientInputLikelyCause());
        document.setClientInputNextCheck(analysis.clientInputNextCheck());
        document.setAnalysisModel(analysis.model());
        document.setAnalysisGeneratedAt(analysis.generatedAt());
    }

    private ErrorAnalysisResult analyzeWithPlanQuota(Input input, ErrorDocument saved) {
        Subscription subscription = subscriptionRepo.findByUserId(input.userId()).orElse(null);
        if (subscription == null) {
            log.warn("INGEST analysis skipped: missing subscription userId={}", input.userId());
            return ErrorAnalysisResult.skipped();
        }

        long analysisLimit = PlanLimits.aiAnalysisLimitPerPeriodForPlan(subscription.getPlan());
        if (subscription.getAiAnalysisCountCurrentPeriod() >= analysisLimit) {
            log.debug("INGEST analysis skipped: quota reached userId={} plan={} count={} limit={}",
                    input.userId(), subscription.getPlan(),
                    subscription.getAiAnalysisCountCurrentPeriod(), analysisLimit);
            return ErrorAnalysisResult.skipped();
        }

        subscription.setAiAnalysisCountCurrentPeriod(subscription.getAiAnalysisCountCurrentPeriod() + 1);
        subscriptionRepo.save(subscription);

        ErrorAnalysisResult analysis;
        try {
            analysis = llmService.analyze(saved);
        } catch (RuntimeException e) {
            log.error("INGEST analysis failed: projectId={} docId={} class={}",
                    input.projectId(), saved.getId(), saved.getExceptionClass(), e);
            return ErrorAnalysisResult.failed();
        }
        if (analysis == null) {
            log.warn("INGEST analysis returned null: projectId={} docId={} class={}",
                    input.projectId(), saved.getId(), saved.getExceptionClass());
            return ErrorAnalysisResult.failed();
        }
        return analysis;
    }

    private void updateRecentHits(ErrorDocument doc) {
        Instant now = Instant.now();
        if (doc.getRecentWindowStart() == null
                || Duration.between(doc.getRecentWindowStart(), now).compareTo(RECENT_WINDOW) > 0) {
            doc.setRecentWindowStart(now);
            doc.setRecentHits(1);
        } else {
            doc.setRecentHits(doc.getRecentHits() + 1);
        }
    }

    private Instant computeExpiresAt(Plan plan, Instant from) {
        return from.plus(Duration.ofDays(PlanLimits.retentionDaysForPlan(plan)));
    }

    private String truncate(String s) {
        if (s == null) return null;
        return s.length() <= MAX_BODY_SIZE ? s : s.substring(0, MAX_BODY_SIZE);
    }

    private void triggerBodyPatternAnalysisIfNeeded(String docId, ErrorDocument fallback) {
        taskExecutor.execute(() -> {
            ErrorDocument refreshed = errorRepo.findById(docId).orElse(fallback);
            int outSize = refreshed.getOutboundRequestBodies().size();
            int inSize  = refreshed.getInboundRequestBodies().size();
            log.debug("INGEST body pattern check: docId={} outSize={} inSize={}", docId, outSize, inSize);
            if (outSize >= 2 || inSize >= 2) {
                List<String> bodies = outSize >= inSize
                    ? refreshed.getOutboundRequestBodies()
                    : refreshed.getInboundRequestBodies();
                String analysis = llmService.analyzeBodyPattern(bodies);
                bodyPort.updateBodyPatternAnalysis(docId, analysis);
            }
        });
    }
}

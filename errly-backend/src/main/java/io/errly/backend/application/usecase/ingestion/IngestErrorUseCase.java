package io.errly.backend.application.usecase.ingestion;

import io.errly.backend.application.usecase.alert.SendNewErrorAlertUseCase;
import io.errly.backend.application.usecase.alert.SendSpikeAlertUseCase;
import io.errly.backend.application.usecase.subscription.EnforceSubscriptionLimitUseCase;
import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.Plan;
import io.errly.backend.domain.port.ErrorDocumentBodyPort;
import io.errly.backend.domain.port.ErrorDocumentRepositoryPort;
import io.errly.backend.domain.port.LlmServicePort;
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

    private static final int BODY_WINDOW_SIZE = 5;
    private static final Duration RECENT_WINDOW = Duration.ofMinutes(5);

    private final ErrorDocumentRepositoryPort errorRepo;
    private final LlmServicePort llmService;
    private final ErrorDocumentBodyPort bodyPort;
    private final EnforceSubscriptionLimitUseCase enforceSubscriptionLimit;
    private final SendNewErrorAlertUseCase sendNewErrorAlert;
    private final SendSpikeAlertUseCase sendSpikeAlert;
    private final TaskExecutor taskExecutor;

    public IngestErrorUseCase(ErrorDocumentRepositoryPort errorRepo,
                              LlmServicePort llmService,
                              ErrorDocumentBodyPort bodyPort,
                              EnforceSubscriptionLimitUseCase enforceSubscriptionLimit,
                              SendNewErrorAlertUseCase sendNewErrorAlert,
                              SendSpikeAlertUseCase sendSpikeAlert,
                              @Qualifier("errlyTaskExecutor") TaskExecutor taskExecutor) {
        this.errorRepo = errorRepo;
        this.llmService = llmService;
        this.bodyPort = bodyPort;
        this.enforceSubscriptionLimit = enforceSubscriptionLimit;
        this.sendNewErrorAlert = sendNewErrorAlert;
        this.sendSpikeAlert = sendSpikeAlert;
        this.taskExecutor = taskExecutor;
    }

    public record Input(String projectId, String userId, Plan plan, Map<String, Object> payload) {}
    public record Output(ErrorDocument document) {}

    public Output execute(Input input) {
        enforceSubscriptionLimit.execute(new EnforceSubscriptionLimitUseCase.Input(input.userId()));

        Map<String, Object> payload = input.payload();
        String topClass  = (String) payload.get("topClass");
        String topMethod = (String) payload.get("topMethod");
        int    topLine   = ((Number) payload.get("topLine")).intValue();

        Map<String, Object> requestMap = (Map<String, Object>) payload.get("request");
        String outboundBody = requestMap != null ? (String) requestMap.get("outboundBody") : null;
        String inboundBody  = requestMap != null ? (String) requestMap.get("inboundBody")  : null;

        Optional<ErrorDocument> existing = errorRepo.findByProjectIdAndTopClassAndTopMethodAndTopLine(
                input.projectId(), topClass, topMethod, topLine);

        if (existing.isPresent()) {
            ErrorDocument doc = existing.get();
            doc.setCount(doc.getCount() + 1);
            doc.setLastSeenAt(Instant.now());
            updateRecentHits(doc);
            if (payload.containsKey("request")) {
                doc.setRequest((Map<String, Object>) payload.get("request"));
            }
            errorRepo.save(doc);

            if (input.plan() != Plan.FREE && doc.getRecentHits() >= 5) {
                sendSpikeAlert.execute(new SendSpikeAlertUseCase.Input(input.projectId(), doc));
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

            return new Output(doc);
        }

        // new document path
        ErrorDocument doc = new ErrorDocument();
        doc.setProjectId(input.projectId());
        doc.setExceptionClass((String) payload.get("exceptionClass"));
        doc.setMessage((String) payload.get("message"));
        doc.setStacktrace((String) payload.get("stacktrace"));
        doc.setTopClass(topClass);
        doc.setTopMethod(topMethod);
        doc.setTopLine(topLine);
        doc.setFirstSeenAt(Instant.now());
        doc.setLastSeenAt(Instant.now());
        doc.setRecentHits(1);
        doc.setRecentWindowStart(Instant.now());

        if (payload.containsKey("request")) {
            doc.setRequest((Map<String, Object>) payload.get("request"));
        }
        if (payload.containsKey("jvm")) {
            doc.setJvm((Map<String, Object>) payload.get("jvm"));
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
        String analysis = llmService.analyze(saved);
        saved.setAnalysis(analysis);
        ErrorDocument finalSaved = errorRepo.save(saved);

        if (input.plan() != Plan.FREE) {
            sendNewErrorAlert.execute(new SendNewErrorAlertUseCase.Input(input.projectId(), finalSaved));
        }

        return new Output(finalSaved);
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

    private void triggerBodyPatternAnalysisIfNeeded(String docId, ErrorDocument fallback) {
        taskExecutor.execute(() -> {
            ErrorDocument refreshed = errorRepo.findById(docId).orElse(fallback);
            int outSize = refreshed.getOutboundRequestBodies().size();
            int inSize  = refreshed.getInboundRequestBodies().size();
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

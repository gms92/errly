package io.errly.backend.service;

import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.Plan;
import io.errly.backend.repository.ErrorDocumentRepository;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
public class ErrorIngestionService {

    private static final int BODY_WINDOW_SIZE = 5;
    private static final Duration RECENT_WINDOW = Duration.ofMinutes(5);

    private final ErrorDocumentRepository repo;
    private final LlmService llmService;
    private final MongoTemplate mongoTemplate;
    private final TaskExecutor taskExecutor;
    private final AlertService alertService;
    private final SubscriptionService subscriptionService;

    public ErrorIngestionService(
            ErrorDocumentRepository repo,
            LlmService llmService,
            MongoTemplate mongoTemplate,
            @Qualifier("errlyTaskExecutor") TaskExecutor taskExecutor,
            AlertService alertService,
            SubscriptionService subscriptionService) {
        this.repo = repo;
        this.llmService = llmService;
        this.mongoTemplate = mongoTemplate;
        this.taskExecutor = taskExecutor;
        this.alertService = alertService;
        this.subscriptionService = subscriptionService;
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

    public ErrorDocument ingest(String projectId, String userId, Plan plan, Map<String, Object> payload) {
        subscriptionService.incrementAndEnforce(userId);
        String topClass  = (String) payload.get("topClass");
        String topMethod = (String) payload.get("topMethod");
        int    topLine   = ((Number) payload.get("topLine")).intValue();

        // extract bodies from request sub-map
        Map<String, Object> requestMap = (Map<String, Object>) payload.get("request");
        String outboundBody = requestMap != null ? (String) requestMap.get("outboundBody") : null;
        String inboundBody  = requestMap != null ? (String) requestMap.get("inboundBody")  : null;

        Optional<ErrorDocument> existing = repo.findByProjectIdAndTopClassAndTopMethodAndTopLine(
                projectId, topClass, topMethod, topLine);

        if (existing.isPresent()) {
            ErrorDocument doc = existing.get();
            doc.setCount(doc.getCount() + 1);
            doc.setLastSeenAt(Instant.now());
            updateRecentHits(doc);
            if (payload.containsKey("request")) {
                doc.setRequest((Map<String, Object>) payload.get("request"));
            }
            repo.save(doc);
            if (plan != Plan.FREE && doc.getRecentHits() >= 5) {
                alertService.onSpike(projectId, doc);
            }

            // atomic push to maintain sliding window
            if (outboundBody != null) {
                mongoTemplate.updateFirst(
                    Query.query(Criteria.where("_id").is(doc.getId())),
                    new Update().push("outboundRequestBodies").slice(-BODY_WINDOW_SIZE).each(outboundBody),
                    ErrorDocument.class
                );
            }
            if (inboundBody != null) {
                mongoTemplate.updateFirst(
                    Query.query(Criteria.where("_id").is(doc.getId())),
                    new Update().push("inboundRequestBodies").slice(-BODY_WINDOW_SIZE).each(inboundBody),
                    ErrorDocument.class
                );
            }

            // trigger async pattern analysis if enough bodies accumulated
            if (outboundBody != null || inboundBody != null) {
                triggerBodyPatternAnalysisIfNeeded(doc.getId(), doc);
            }

            return doc;
        }

        // new document
        ErrorDocument doc = new ErrorDocument();
        doc.setProjectId(projectId);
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
        if (outboundBody != null) doc.getOutboundRequestBodies().add(outboundBody);
        if (inboundBody  != null) doc.getInboundRequestBodies().add(inboundBody);

        ErrorDocument saved = repo.save(doc);
        String analysis = llmService.analyze(saved);
        saved.setAnalysis(analysis);
        ErrorDocument finalSaved = repo.save(saved);
        if (plan != Plan.FREE) {
            alertService.onNewError(projectId, finalSaved);
        }
        return finalSaved;
    }

    private void triggerBodyPatternAnalysisIfNeeded(String docId, ErrorDocument fallback) {
        ErrorDocument refreshed = repo.findById(docId).orElse(fallback);
        if (refreshed == null) return;

        int outSize = refreshed.getOutboundRequestBodies().size();
        int inSize  = refreshed.getInboundRequestBodies().size();

        if (outSize >= 2 || inSize >= 2) {
            List<String> bodies = outSize >= inSize
                ? refreshed.getOutboundRequestBodies()
                : refreshed.getInboundRequestBodies();
            taskExecutor.execute(() -> {
                String analysis = llmService.analyzeBodyPattern(bodies);
                mongoTemplate.updateFirst(
                    Query.query(Criteria.where("_id").is(docId)),
                    Update.update("bodyPatternAnalysis", analysis),
                    ErrorDocument.class
                );
            });
        }
    }
}

package io.errortracker.backend.service;

import io.errortracker.backend.domain.ErrorDocument;
import io.errortracker.backend.repository.ErrorDocumentRepository;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;

@Service
public class ErrorIngestionService {

    private final ErrorDocumentRepository repo;
    private final LlmService llmService;

    public ErrorIngestionService(ErrorDocumentRepository repo, LlmService llmService) {
        this.repo = repo;
        this.llmService = llmService;
    }

    public ErrorDocument ingest(String projectId, Map<String, Object> payload) {
        String topClass = (String) payload.get("topClass");
        String topMethod = (String) payload.get("topMethod");
        int topLine = ((Number) payload.get("topLine")).intValue();

        Optional<ErrorDocument> existing = repo.findByProjectIdAndTopClassAndTopMethodAndTopLine(
            projectId, topClass, topMethod, topLine);

        if (existing.isPresent()) {
            ErrorDocument doc = existing.get();
            doc.setCount(doc.getCount() + 1);
            doc.setLastSeenAt(Instant.now());
            return repo.save(doc);
        }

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

        if (payload.containsKey("request")) {
            doc.setRequest((Map<String, Object>) payload.get("request"));
        }
        if (payload.containsKey("jvm")) {
            doc.setJvm((Map<String, Object>) payload.get("jvm"));
        }

        ErrorDocument saved = repo.save(doc);

        String analysis = llmService.analyze(saved);
        saved.setAnalysis(analysis);
        return repo.save(saved);
    }
}

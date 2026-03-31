package io.errly.backend.boundaries;

import io.errly.backend.application.usecase.ingestion.IngestErrorUseCase;
import io.errly.backend.domain.Plan;
import io.errly.backend.domain.Subscription;
import io.errly.backend.domain.port.ApiKeyRepositoryPort;
import io.errly.backend.domain.port.PasswordEncoderPort;
import io.errly.backend.domain.port.SubscriptionRepositoryPort;
import io.errly.backend.exception.ErrorLimitExceededException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api/errors")
public class ErrorIngestionBoundary {

    private static final Logger log = LoggerFactory.getLogger(ErrorIngestionBoundary.class);

    private final ApiKeyRepositoryPort apiKeyRepo;
    private final IngestErrorUseCase ingestUseCase;
    private final PasswordEncoderPort encoder;
    private final SubscriptionRepositoryPort subscriptionRepo;

    public ErrorIngestionBoundary(ApiKeyRepositoryPort apiKeyRepo,
                                  IngestErrorUseCase ingestUseCase,
                                  PasswordEncoderPort encoder,
                                  SubscriptionRepositoryPort subscriptionRepo) {
        this.apiKeyRepo = apiKeyRepo;
        this.ingestUseCase = ingestUseCase;
        this.encoder = encoder;
        this.subscriptionRepo = subscriptionRepo;
    }

    @PostMapping
    public ResponseEntity<Void> ingest(
            @RequestHeader("X-API-Key") String apiKey,
            @RequestBody Map<String, Object> payload) {

        if (apiKey == null || apiKey.length() < 8) {
            return ResponseEntity.status(401).build();
        }

        String prefix = apiKey.substring(0, 8);
        var matchedKey = apiKeyRepo.findByKeyPrefix(prefix)
            .filter(k -> encoder.matches(apiKey, k.getKeyHash()));

        if (matchedKey.isEmpty()) {
            return ResponseEntity.status(401).build();
        }

        var key = matchedKey.get();
        String projectId = key.getProject().getId();
        String userId = key.getProject().getUser().getId();

        Plan plan = subscriptionRepo.findByUserId(userId)
            .map(Subscription::getPlan)
            .orElse(Plan.FREE);

        log.info("INGEST payload: {}", payload);
        ingestUseCase.execute(new IngestErrorUseCase.Input(projectId, userId, plan, payload));
        return ResponseEntity.accepted().build();
    }

    @ExceptionHandler(ErrorLimitExceededException.class)
    public ResponseEntity<Map<String, Object>> handleLimitExceeded(ErrorLimitExceededException ex) {
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).body(Map.of(
            "error", "monthly_limit_exceeded",
            "plan", ex.getPlan().name(),
            "limit", ex.getLimit()
        ));
    }
}

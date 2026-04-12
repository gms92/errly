package io.errly.backend.boundaries;

import io.errly.backend.application.usecase.trackedmethod.IngestTrackedMethodUseCase;
import io.errly.backend.config.RateLimitingConfig;
import io.errly.backend.domain.Plan;
import io.errly.backend.domain.Subscription;
import io.errly.backend.domain.port.ApiKeyRepositoryPort;
import io.errly.backend.domain.port.PasswordEncoderPort;
import io.errly.backend.domain.port.SubscriptionRepositoryPort;
import io.errly.backend.exception.ErrorLimitExceededException;
import io.github.bucket4j.Bucket;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@ConditionalOnBean(IngestTrackedMethodUseCase.class)
@RequestMapping("/api/tracked-methods")
public class TrackedMethodIngestionBoundary {

    private static final Logger log = LoggerFactory.getLogger(TrackedMethodIngestionBoundary.class);

    private final ApiKeyRepositoryPort apiKeyRepo;
    private final IngestTrackedMethodUseCase ingestUseCase;
    private final PasswordEncoderPort encoder;
    private final SubscriptionRepositoryPort subscriptionRepo;
    private final RateLimitingConfig rateLimitingConfig;

    public TrackedMethodIngestionBoundary(ApiKeyRepositoryPort apiKeyRepo,
                                          IngestTrackedMethodUseCase ingestUseCase,
                                          PasswordEncoderPort encoder,
                                          SubscriptionRepositoryPort subscriptionRepo,
                                          RateLimitingConfig rateLimitingConfig) {
        this.apiKeyRepo = apiKeyRepo;
        this.ingestUseCase = ingestUseCase;
        this.encoder = encoder;
        this.subscriptionRepo = subscriptionRepo;
        this.rateLimitingConfig = rateLimitingConfig;
    }

    @PostMapping
    public ResponseEntity<Void> ingest(@RequestHeader("X-API-Key") String apiKey,
                                       @RequestBody @Valid IngestTrackedMethodRequest payload) {
        if (apiKey == null || apiKey.length() < 8) {
            log.debug("TRACKED_METHODS rejected: API key absent or too short");
            return ResponseEntity.status(401).build();
        }

        String prefix = apiKey.substring(0, 8);
        Bucket bucket = rateLimitingConfig.ingestBucketFor(prefix);
        if (!bucket.tryConsume(1)) {
            log.debug("TRACKED_METHODS rate-limited: prefix={}", prefix);
            return ResponseEntity.status(429).build();
        }

        var matchedKey = apiKeyRepo.findByKeyPrefix(prefix)
                .filter(k -> encoder.matches(apiKey, k.getKeyHash()));

        if (matchedKey.isEmpty()) {
            log.debug("TRACKED_METHODS rejected: no API key matched prefix={}", prefix);
            return ResponseEntity.status(401).build();
        }

        var key = matchedKey.get();
        String projectId = key.getProject().getId();
        String userId = key.getProject().getUser().getId();

        Plan plan = subscriptionRepo.findByUserId(userId)
                .map(Subscription::getPlan)
                .orElse(Plan.FREE);

        log.debug("TRACKED_METHODS accepted: projectId={} userId={} plan={}", projectId, userId, plan);
        log.info("TRACKED_METHODS projectId={} class={} method={}", projectId, payload.className(), payload.methodName());
        ingestUseCase.execute(new IngestTrackedMethodUseCase.Input(projectId, userId, plan, payload));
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

    @ExceptionHandler(org.springframework.web.bind.MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> handleValidation(
            org.springframework.web.bind.MethodArgumentNotValidException ex) {
        String msg = ex.getBindingResult().getFieldErrors().stream()
                .map(e -> e.getField() + ": " + e.getDefaultMessage())
                .findFirst()
                .orElse("invalid request");
        return ResponseEntity.badRequest().body(Map.of("error", msg));
    }
}

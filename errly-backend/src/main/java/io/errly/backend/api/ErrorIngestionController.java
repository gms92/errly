package io.errly.backend.api;

import io.errly.backend.domain.ApiKey;
import io.errly.backend.domain.Plan;
import io.errly.backend.domain.Subscription;
import io.errly.backend.exception.ErrorLimitExceededException;
import io.errly.backend.repository.ApiKeyRepository;
import io.errly.backend.repository.SubscriptionRepository;
import io.errly.backend.service.ErrorIngestionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api/errors")
public class ErrorIngestionController {

    private static final Logger log = LoggerFactory.getLogger(ErrorIngestionController.class);

    private final ApiKeyRepository apiKeyRepo;
    private final ErrorIngestionService ingestionService;
    private final BCryptPasswordEncoder encoder;
    private final SubscriptionRepository subscriptionRepo;

    public ErrorIngestionController(ApiKeyRepository apiKeyRepo,
                                    ErrorIngestionService ingestionService,
                                    BCryptPasswordEncoder encoder,
                                    SubscriptionRepository subscriptionRepo) {
        this.apiKeyRepo = apiKeyRepo;
        this.ingestionService = ingestionService;
        this.encoder = encoder;
        this.subscriptionRepo = subscriptionRepo;
    }

    @PostMapping
    @Transactional(readOnly = true)
    public ResponseEntity<Void> ingest(
            @RequestHeader("X-API-Key") String apiKey,
            @RequestBody Map<String, Object> payload) {

        if (apiKey == null || apiKey.length() < 8) {
            return ResponseEntity.status(401).build();
        }

        String prefix = apiKey.substring(0, 8);
        Optional<ApiKey> matchedKey = apiKeyRepo.findByKeyPrefix(prefix)
            .filter(k -> encoder.matches(apiKey, k.getKeyHash()));

        if (matchedKey.isEmpty()) {
            return ResponseEntity.status(401).build();
        }

        ApiKey key = matchedKey.get();
        String projectId = key.getProject().getId();
        String userId = key.getProject().getUser().getId();

        Plan plan = subscriptionRepo.findByUserId(userId)
            .map(Subscription::getPlan)
            .orElse(Plan.FREE);

        log.info("INGEST payload: {}", payload);
        ingestionService.ingest(projectId, userId, plan, payload);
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

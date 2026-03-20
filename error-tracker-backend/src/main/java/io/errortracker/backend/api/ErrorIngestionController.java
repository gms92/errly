package io.errortracker.backend.api;

import io.errortracker.backend.domain.ApiKey;
import io.errortracker.backend.repository.ApiKeyRepository;
import io.errortracker.backend.service.ErrorIngestionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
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

    public ErrorIngestionController(ApiKeyRepository apiKeyRepo,
                                    ErrorIngestionService ingestionService,
                                    BCryptPasswordEncoder encoder) {
        this.apiKeyRepo = apiKeyRepo;
        this.ingestionService = ingestionService;
        this.encoder = encoder;
    }

    @PostMapping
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

        String projectId = matchedKey.get().getProject().getId();
        log.info("INGEST payload: {}", payload);
        ingestionService.ingest(projectId, payload);
        return ResponseEntity.accepted().build();
    }
}

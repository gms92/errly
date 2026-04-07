package io.errly.backend.domain.port;

import io.errly.backend.domain.ApiKey;
import java.util.Optional;

public interface ApiKeyRepositoryPort {
    ApiKey save(ApiKey apiKey);
    Optional<ApiKey> findByKeyPrefix(String keyPrefix);
    Optional<ApiKey> findByKeyHash(String keyHash);
    void deleteByProjectId(String projectId);
}

package io.errly.backend.domain.port;

import io.errly.backend.domain.ApiKey;
import java.util.List;

public interface ApiKeyRepositoryPort {
    ApiKey save(ApiKey apiKey);
    List<ApiKey> findByKeyPrefix(String keyPrefix);
}

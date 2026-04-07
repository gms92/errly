package io.errly.backend.infrastructure.persistence;

import io.errly.backend.domain.ApiKey;
import io.errly.backend.domain.port.ApiKeyRepositoryPort;
import io.errly.backend.repository.ApiKeyRepository;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import java.util.Optional;

@Repository
public class JpaApiKeyRepository implements ApiKeyRepositoryPort {

    private final ApiKeyRepository springRepo;

    public JpaApiKeyRepository(ApiKeyRepository springRepo) {
        this.springRepo = springRepo;
    }

    @Override
    public ApiKey save(ApiKey apiKey) {
        return springRepo.save(apiKey);
    }

    @Override
    public Optional<ApiKey> findByKeyPrefix(String keyPrefix) {
        return springRepo.findByKeyPrefix(keyPrefix);
    }

    @Override
    public Optional<ApiKey> findByKeyHash(String keyHash) {
        return springRepo.findByKeyHash(keyHash);
    }

    @Override
    @Transactional
    public void deleteByProjectId(String projectId) {
        springRepo.deleteByProject_Id(projectId);
    }
}

package io.errly.backend.repository;

import io.errly.backend.domain.ApiKey;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface ApiKeyRepository extends JpaRepository<ApiKey, String> {
    Optional<ApiKey> findByKeyHash(String keyHash);
    Optional<ApiKey> findByKeyPrefix(String keyPrefix);

    @org.springframework.transaction.annotation.Transactional
    void deleteByProject_Id(String projectId);
}

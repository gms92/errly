package io.errly.backend.domain.port;

import io.errly.backend.domain.ErrorRule;
import java.util.List;
import java.util.Optional;

public interface ErrorRuleRepositoryPort {
    Optional<ErrorRule> findBySignature(String projectId, String exceptionClass, String requestUri);
    List<ErrorRule> findAllByProjectId(String projectId);
    ErrorRule save(ErrorRule rule);
    void deleteById(String id);
}

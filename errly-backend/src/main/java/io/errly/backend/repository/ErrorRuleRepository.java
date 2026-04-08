package io.errly.backend.repository;

import io.errly.backend.domain.ErrorRule;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface ErrorRuleRepository extends JpaRepository<ErrorRule, String> {
    Optional<ErrorRule> findByProjectIdAndExceptionClassAndRequestUri(
            String projectId, String exceptionClass, String requestUri);
    List<ErrorRule> findAllByProjectId(String projectId);
}

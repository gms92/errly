package io.errly.backend.infrastructure.persistence;

import io.errly.backend.domain.ErrorRule;
import io.errly.backend.domain.port.ErrorRuleRepositoryPort;
import io.errly.backend.repository.ErrorRuleRepository;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import java.util.Optional;

@Repository
public class JpaErrorRuleRepository implements ErrorRuleRepositoryPort {

    private final ErrorRuleRepository springRepo;

    public JpaErrorRuleRepository(ErrorRuleRepository springRepo) {
        this.springRepo = springRepo;
    }

    @Override
    public Optional<ErrorRule> findBySignature(String projectId, String exceptionClass, String requestUri) {
        return springRepo.findByProjectIdAndExceptionClassAndRequestUri(projectId, exceptionClass, requestUri);
    }

    @Override
    public List<ErrorRule> findAllByProjectId(String projectId) {
        return springRepo.findAllByProjectId(projectId);
    }

    @Override
    public ErrorRule save(ErrorRule rule) {
        return springRepo.save(rule);
    }

    @Override
    @Transactional
    public void deleteById(String id) {
        springRepo.deleteById(id);
    }
}

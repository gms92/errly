package io.errly.backend.application.usecase.errorrule;

import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.ErrorRuleStatus;
import io.errly.backend.domain.port.ErrorDocumentRepositoryPort;
import io.errly.backend.domain.port.ErrorRuleRepositoryPort;
import io.errly.backend.domain.port.ProjectRepositoryPort;
import org.springframework.stereotype.Component;

@Component
public class ReopenIgnoredErrorUseCase {

    private final ErrorDocumentRepositoryPort errorRepo;
    private final ErrorRuleRepositoryPort errorRuleRepo;
    private final ProjectRepositoryPort projectRepo;

    public ReopenIgnoredErrorUseCase(ErrorDocumentRepositoryPort errorRepo,
                                     ErrorRuleRepositoryPort errorRuleRepo,
                                     ProjectRepositoryPort projectRepo) {
        this.errorRepo = errorRepo;
        this.errorRuleRepo = errorRuleRepo;
        this.projectRepo = projectRepo;
    }

    public record Input(String errorDocumentId, String userId) {}
    public record Output() {}

    public Output execute(Input input) {
        ErrorDocument doc = errorRepo.findById(input.errorDocumentId()).orElse(null);
        if (doc == null) return new Output();

        boolean ownsProject = projectRepo.findByUserId(input.userId())
                .stream().anyMatch(p -> p.getId().equals(doc.getProjectId()));
        if (!ownsProject) return new Output();

        String uri = doc.getRequest() != null && doc.getRequest().get("endpoint") != null
                ? (String) doc.getRequest().get("endpoint") : "";

        errorRuleRepo.findBySignature(doc.getProjectId(), doc.getExceptionClass(), uri)
                .filter(rule -> rule.getStatus() == ErrorRuleStatus.IGNORED)
                .ifPresent(rule -> errorRuleRepo.deleteById(rule.getId()));

        return new Output();
    }
}

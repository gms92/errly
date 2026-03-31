package io.errly.backend.application.usecase.dashboard;

import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.port.ErrorDocumentRepositoryPort;
import io.errly.backend.domain.port.ProjectRepositoryPort;
import org.springframework.stereotype.Component;

@Component
public class GetErrorDetailUseCase {

    private final ErrorDocumentRepositoryPort errorRepo;
    private final ProjectRepositoryPort projectRepo;

    public GetErrorDetailUseCase(ErrorDocumentRepositoryPort errorRepo, ProjectRepositoryPort projectRepo) {
        this.errorRepo = errorRepo;
        this.projectRepo = projectRepo;
    }

    public record Input(String errorId, String userId) {}
    public record Output(ErrorDocument error) {}

    public Output execute(Input input) {
        ErrorDocument doc = errorRepo.findById(input.errorId()).orElse(null);
        if (doc == null) return new Output(null);

        boolean ownsProject = projectRepo.findByUserId(input.userId())
                .stream()
                .anyMatch(p -> p.getId().equals(doc.getProjectId()));

        return new Output(ownsProject ? doc : null);
    }
}

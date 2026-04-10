package io.errly.backend.application.usecase.project;

import io.errly.backend.domain.Project;
import io.errly.backend.domain.port.ApiKeyRepositoryPort;
import io.errly.backend.domain.port.ErrorDocumentRepositoryPort;
import io.errly.backend.domain.port.ProjectRepositoryPort;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class DeleteProjectUseCase {

    private final ProjectRepositoryPort projectRepository;
    private final ApiKeyRepositoryPort apiKeyRepository;
    private final ErrorDocumentRepositoryPort errorRepository;

    public DeleteProjectUseCase(ProjectRepositoryPort projectRepository,
                                ApiKeyRepositoryPort apiKeyRepository,
                                ErrorDocumentRepositoryPort errorRepository) {
        this.projectRepository = projectRepository;
        this.apiKeyRepository = apiKeyRepository;
        this.errorRepository = errorRepository;
    }

    public record Input(String projectId, String requestingUserId) {}

    @Transactional
    public void execute(Input input) {
        Project project = projectRepository.findById(input.projectId())
                .orElseThrow(() -> new IllegalArgumentException("Project not found: " + input.projectId()));

        if (!project.getUser().getId().equals(input.requestingUserId())) {
            throw new SecurityException("User does not own this project");
        }

        apiKeyRepository.deleteByProjectId(input.projectId());
        errorRepository.deleteByProjectId(input.projectId());
        projectRepository.deleteById(input.projectId());
    }
}

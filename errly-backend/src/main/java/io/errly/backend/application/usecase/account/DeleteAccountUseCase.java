package io.errly.backend.application.usecase.account;

import io.errly.backend.domain.Project;
import io.errly.backend.domain.port.*;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Component
public class DeleteAccountUseCase {

    private final ProjectRepositoryPort projectRepo;
    private final ApiKeyRepositoryPort apiKeyRepo;
    private final ErrorDocumentRepositoryPort errorRepo;
    private final SubscriptionRepositoryPort subscriptionRepo;
    private final UserRepositoryPort userRepo;

    public DeleteAccountUseCase(ProjectRepositoryPort projectRepo,
                                ApiKeyRepositoryPort apiKeyRepo,
                                ErrorDocumentRepositoryPort errorRepo,
                                SubscriptionRepositoryPort subscriptionRepo,
                                UserRepositoryPort userRepo) {
        this.projectRepo = projectRepo;
        this.apiKeyRepo = apiKeyRepo;
        this.errorRepo = errorRepo;
        this.subscriptionRepo = subscriptionRepo;
        this.userRepo = userRepo;
    }

    public record Input(String userId) {}

    @Transactional
    public void execute(Input input) {
        List<Project> projects = projectRepo.findByUserId(input.userId());
        for (Project project : projects) {
            apiKeyRepo.deleteByProjectId(project.getId());
            errorRepo.deleteByProjectId(project.getId());
        }
        projectRepo.deleteByUserId(input.userId());
        subscriptionRepo.deleteByUserId(input.userId());
        userRepo.deleteById(input.userId());
    }
}

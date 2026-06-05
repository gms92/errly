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
    private final SlackWorkspaceConnectionRepositoryPort slackWorkspaceRepo;
    private final DiscordConnectionRepositoryPort discordConnectionRepo;
    private final TelegramConnectionRepositoryPort telegramConnectionRepo;
    private final OAuthAccountRepositoryPort oAuthAccountRepo;
    private final UserRepositoryPort userRepo;

    public DeleteAccountUseCase(ProjectRepositoryPort projectRepo,
                                ApiKeyRepositoryPort apiKeyRepo,
                                ErrorDocumentRepositoryPort errorRepo,
                                SubscriptionRepositoryPort subscriptionRepo,
                                SlackWorkspaceConnectionRepositoryPort slackWorkspaceRepo,
                                DiscordConnectionRepositoryPort discordConnectionRepo,
                                TelegramConnectionRepositoryPort telegramConnectionRepo,
                                OAuthAccountRepositoryPort oAuthAccountRepo,
                                UserRepositoryPort userRepo) {
        this.projectRepo = projectRepo;
        this.apiKeyRepo = apiKeyRepo;
        this.errorRepo = errorRepo;
        this.subscriptionRepo = subscriptionRepo;
        this.slackWorkspaceRepo = slackWorkspaceRepo;
        this.discordConnectionRepo = discordConnectionRepo;
        this.telegramConnectionRepo = telegramConnectionRepo;
        this.oAuthAccountRepo = oAuthAccountRepo;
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
        slackWorkspaceRepo.deleteByUserId(input.userId());
        discordConnectionRepo.deleteByUserId(input.userId());
        telegramConnectionRepo.deleteByUserId(input.userId());
        oAuthAccountRepo.deleteByUserId(input.userId());
        userRepo.deleteById(input.userId());
    }
}

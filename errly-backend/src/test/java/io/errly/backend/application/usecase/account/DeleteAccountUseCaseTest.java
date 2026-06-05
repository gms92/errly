package io.errly.backend.application.usecase.account;

import io.errly.backend.domain.Project;
import io.errly.backend.domain.port.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class DeleteAccountUseCaseTest {

    ProjectRepositoryPort projectRepo;
    ApiKeyRepositoryPort apiKeyRepo;
    ErrorDocumentRepositoryPort errorRepo;
    SubscriptionRepositoryPort subscriptionRepo;
    SlackWorkspaceConnectionRepositoryPort slackRepo;
    DiscordConnectionRepositoryPort discordRepo;
    TelegramConnectionRepositoryPort telegramRepo;
    OAuthAccountRepositoryPort oAuthAccountRepo;
    UserRepositoryPort userRepo;
    DeleteAccountUseCase useCase;

    @BeforeEach
    void setUp() {
        projectRepo = mock(ProjectRepositoryPort.class);
        apiKeyRepo = mock(ApiKeyRepositoryPort.class);
        errorRepo = mock(ErrorDocumentRepositoryPort.class);
        subscriptionRepo = mock(SubscriptionRepositoryPort.class);
        slackRepo = mock(SlackWorkspaceConnectionRepositoryPort.class);
        discordRepo = mock(DiscordConnectionRepositoryPort.class);
        telegramRepo = mock(TelegramConnectionRepositoryPort.class);
        oAuthAccountRepo = mock(OAuthAccountRepositoryPort.class);
        userRepo = mock(UserRepositoryPort.class);
        useCase = new DeleteAccountUseCase(
                projectRepo,
                apiKeyRepo,
                errorRepo,
                subscriptionRepo,
                slackRepo,
                discordRepo,
                telegramRepo,
                oAuthAccountRepo,
                userRepo
        );
    }

    private Project project(String id) {
        Project p = mock(Project.class);
        when(p.getId()).thenReturn(id);
        return p;
    }

    @Test
    void deletes_api_keys_and_errors_for_each_project() {
        Project p1 = project("p1");
        Project p2 = project("p2");
        when(projectRepo.findByUserId("user1")).thenReturn(List.of(p1, p2));

        useCase.execute(new DeleteAccountUseCase.Input("user1"));

        verify(apiKeyRepo).deleteByProjectId("p1");
        verify(apiKeyRepo).deleteByProjectId("p2");
        verify(errorRepo).deleteByProjectId("p1");
        verify(errorRepo).deleteByProjectId("p2");
    }

    @Test
    void deletes_projects_subscription_and_user() {
        Project p1 = project("p1");
        when(projectRepo.findByUserId("user1")).thenReturn(List.of(p1));

        useCase.execute(new DeleteAccountUseCase.Input("user1"));

        verify(projectRepo).deleteByUserId("user1");
        verify(subscriptionRepo).deleteByUserId("user1");
        verify(slackRepo).deleteByUserId("user1");
        verify(discordRepo).deleteByUserId("user1");
        verify(telegramRepo).deleteByUserId("user1");
        verify(oAuthAccountRepo).deleteByUserId("user1");
        verify(userRepo).deleteById("user1");
    }

    @Test
    void works_when_user_has_no_projects() {
        when(projectRepo.findByUserId("user1")).thenReturn(List.of());

        useCase.execute(new DeleteAccountUseCase.Input("user1"));

        verify(apiKeyRepo, never()).deleteByProjectId(any());
        verify(errorRepo, never()).deleteByProjectId(any());
        verify(projectRepo).deleteByUserId("user1");
        verify(subscriptionRepo).deleteByUserId("user1");
        verify(slackRepo).deleteByUserId("user1");
        verify(discordRepo).deleteByUserId("user1");
        verify(telegramRepo).deleteByUserId("user1");
        verify(oAuthAccountRepo).deleteByUserId("user1");
        verify(userRepo).deleteById("user1");
    }
}

package io.errly.backend.application.usecase.slack;

import io.errly.backend.domain.SlackWorkspaceConnection;
import io.errly.backend.domain.User;
import io.errly.backend.domain.port.SlackWorkspaceConnectionRepositoryPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import io.errly.backend.infrastructure.slack.SlackApiClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class HandleSlackOAuthCallbackUseCaseTest {

    UserRepositoryPort userRepo;
    SlackWorkspaceConnectionRepositoryPort repo;
    SlackApiClient slackApiClient;
    HandleSlackOAuthCallbackUseCase useCase;

    @BeforeEach
    void setUp() {
        userRepo = mock(UserRepositoryPort.class);
        repo = mock(SlackWorkspaceConnectionRepositoryPort.class);
        slackApiClient = mock(SlackApiClient.class);
        useCase = new HandleSlackOAuthCallbackUseCase(userRepo, repo, slackApiClient);
    }

    @Test
    void replacesExistingWorkspaceConnectionForUser() {
        when(userRepo.findByEmail("user@example.com")).thenReturn(Optional.of(user("user-1")));
        when(slackApiClient.exchangeOAuthCode("code-123")).thenReturn(new SlackApiClient.OAuthExchange(
                "xoxb-token",
                "T1",
                "Errly Workspace",
                "B1"
        ));
        when(repo.findByUserId("user-1")).thenReturn(Optional.of(existingConnection("user-1", "T0")));

        useCase.execute(new HandleSlackOAuthCallbackUseCase.Input("user@example.com", "code-123"));

        verify(repo).save(argThat(saved ->
                saved.getUserId().equals("user-1")
                        && saved.getSlackTeamId().equals("T1")
                        && saved.getSlackTeamName().equals("Errly Workspace")
        ));
    }

    private User user(String id) {
        User user = new User();
        user.setEmail(id + "@example.com");
        try {
            var field = User.class.getDeclaredField("id");
            field.setAccessible(true);
            field.set(user, id);
            return user;
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private SlackWorkspaceConnection existingConnection(String userId, String teamId) {
        SlackWorkspaceConnection connection = new SlackWorkspaceConnection();
        connection.setUserId(userId);
        connection.setSlackTeamId(teamId);
        connection.setSlackTeamName("Old Workspace");
        connection.setBotAccessToken("old-token");
        connection.setBotUserId("B0");
        return connection;
    }
}

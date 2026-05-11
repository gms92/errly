package io.errly.backend.application.usecase.slack;

import io.errly.backend.domain.SlackWorkspaceConnection;
import io.errly.backend.domain.User;
import io.errly.backend.domain.port.SlackWorkspaceConnectionRepositoryPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GetSlackWorkspaceSummaryUseCaseTest {

    UserRepositoryPort userRepo;
    SlackWorkspaceConnectionRepositoryPort repo;
    GetSlackWorkspaceSummaryUseCase useCase;

    @BeforeEach
    void setUp() {
        userRepo = mock(UserRepositoryPort.class);
        repo = mock(SlackWorkspaceConnectionRepositoryPort.class);
        useCase = new GetSlackWorkspaceSummaryUseCase(userRepo, repo);
    }

    @Test
    void returnsConnectedWorkspaceSummary() {
        when(userRepo.findByEmail("user@example.com")).thenReturn(Optional.of(user("user-1")));
        when(repo.findByUserId("user-1")).thenReturn(Optional.of(connection("user-1")));

        GetSlackWorkspaceSummaryUseCase.Output output =
                useCase.execute(new GetSlackWorkspaceSummaryUseCase.Input("user@example.com"));

        assertThat(output).isEqualTo(new GetSlackWorkspaceSummaryUseCase.Output("T1", "Errly Workspace"));
    }

    @Test
    void returnsNullWhenNoConnectionExists() {
        when(userRepo.findByEmail("user@example.com")).thenReturn(Optional.of(user("user-1")));
        when(repo.findByUserId("user-1")).thenReturn(Optional.empty());

        GetSlackWorkspaceSummaryUseCase.Output output =
                useCase.execute(new GetSlackWorkspaceSummaryUseCase.Input("user@example.com"));

        assertThat(output).isNull();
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

    private SlackWorkspaceConnection connection(String userId) {
        SlackWorkspaceConnection connection = new SlackWorkspaceConnection();
        connection.setUserId(userId);
        connection.setSlackTeamId("T1");
        connection.setSlackTeamName("Errly Workspace");
        return connection;
    }
}

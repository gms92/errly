package io.errly.backend.application.usecase.slack;

import io.errly.backend.domain.User;
import io.errly.backend.domain.port.SlackWorkspaceConnectionRepositoryPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DisconnectSlackWorkspaceUseCaseTest {

    UserRepositoryPort userRepo;
    SlackWorkspaceConnectionRepositoryPort repo;
    DisconnectSlackWorkspaceUseCase useCase;

    @BeforeEach
    void setUp() {
        userRepo = mock(UserRepositoryPort.class);
        repo = mock(SlackWorkspaceConnectionRepositoryPort.class);
        useCase = new DisconnectSlackWorkspaceUseCase(userRepo, repo);
    }

    @Test
    void deletesWorkspaceConnectionForAuthenticatedUser() {
        when(userRepo.findByEmail("user@example.com")).thenReturn(Optional.of(user("user-1")));

        useCase.execute(new DisconnectSlackWorkspaceUseCase.Input("user@example.com"));

        verify(repo).deleteByUserId("user-1");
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
}

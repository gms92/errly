package io.errly.backend.application.usecase.discord;

import io.errly.backend.domain.DiscordConnection;
import io.errly.backend.domain.User;
import io.errly.backend.domain.port.DiscordConnectionRepositoryPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DisconnectDiscordConnectionUseCaseTest {

    UserRepositoryPort userRepo;
    DiscordConnectionRepositoryPort repo;
    DisconnectDiscordConnectionUseCase useCase;

    @BeforeEach
    void setUp() {
        userRepo = mock(UserRepositoryPort.class);
        repo = mock(DiscordConnectionRepositoryPort.class);
        useCase = new DisconnectDiscordConnectionUseCase(userRepo, repo);
    }

    @Test
    void disconnectsStoredDiscordConnection() {
        when(userRepo.findByEmail("user@example.com")).thenReturn(Optional.of(user("user-1")));
        DiscordConnection connection = new DiscordConnection();
        connection.setUserId("user-1");
        when(repo.findByUserId("user-1")).thenReturn(Optional.of(connection));

        useCase.execute(new DisconnectDiscordConnectionUseCase.Input("user@example.com"));

        verify(repo).delete(connection);
    }

    private User user(String id) {
        User user = new User();
        user.setEmail("user@example.com");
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

package io.errly.backend.application.usecase.telegram;

import io.errly.backend.domain.TelegramConnection;
import io.errly.backend.domain.User;
import io.errly.backend.domain.port.TelegramConnectionRepositoryPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ConnectTelegramUseCaseTest {

    UserRepositoryPort userRepo;
    TelegramConnectionRepositoryPort repo;
    ConnectTelegramUseCase useCase;

    @BeforeEach
    void setUp() {
        userRepo = mock(UserRepositoryPort.class);
        repo = mock(TelegramConnectionRepositoryPort.class);
        useCase = new ConnectTelegramUseCase(userRepo, repo);
    }

    @Test
    void createsTelegramConnectionWhenMissing() {
        when(userRepo.findByEmail("user@example.com")).thenReturn(Optional.of(user("user-1")));
        when(repo.findByUserId("user-1")).thenReturn(Optional.empty());

        useCase.execute(new ConnectTelegramUseCase.Input("user@example.com", "tg-1", "errly_bot_user"));

        verify(repo).save(argThat(connection ->
                "user-1".equals(connection.getUserId())
                        && "tg-1".equals(connection.getTelegramUserId())
                        && "errly_bot_user".equals(connection.getTelegramUsername())
                        && connection.getConnectedAt() != null
                        && connection.getUpdatedAt() != null
        ));
    }

    @Test
    void reconcilesExistingTelegramConnection() {
        when(userRepo.findByEmail("user@example.com")).thenReturn(Optional.of(user("user-1")));
        TelegramConnection existing = new TelegramConnection();
        existing.setId("conn-1");
        existing.setUserId("user-1");
        existing.setTelegramUserId("tg-old");
        existing.setTelegramUsername("old_name");
        Instant connectedAt = Instant.parse("2026-06-01T10:15:30Z");
        existing.setConnectedAt(connectedAt);
        existing.setUpdatedAt(connectedAt);
        when(repo.findByUserId("user-1")).thenReturn(Optional.of(existing));

        useCase.execute(new ConnectTelegramUseCase.Input("user@example.com", "tg-2", "new_name"));

        verify(repo).save(argThat(connection ->
                "conn-1".equals(connection.getId())
                        && "user-1".equals(connection.getUserId())
                        && "tg-2".equals(connection.getTelegramUserId())
                        && "new_name".equals(connection.getTelegramUsername())
                        && connectedAt.equals(connection.getConnectedAt())
                        && connection.getUpdatedAt() != null
                        && connection.getUpdatedAt().isAfter(connectedAt)
        ));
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

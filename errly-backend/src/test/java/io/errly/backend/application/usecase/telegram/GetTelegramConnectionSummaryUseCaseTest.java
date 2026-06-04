package io.errly.backend.application.usecase.telegram;

import io.errly.backend.domain.TelegramConnection;
import io.errly.backend.domain.User;
import io.errly.backend.domain.port.TelegramConnectionRepositoryPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GetTelegramConnectionSummaryUseCaseTest {

    UserRepositoryPort userRepo;
    TelegramConnectionRepositoryPort repo;
    GetTelegramConnectionSummaryUseCase useCase;

    @BeforeEach
    void setUp() {
        userRepo = mock(UserRepositoryPort.class);
        repo = mock(TelegramConnectionRepositoryPort.class);
        useCase = new GetTelegramConnectionSummaryUseCase(userRepo, repo);
    }

    @Test
    void returnsTelegramConnectionSummaryForCurrentUser() {
        when(userRepo.findByEmail("user@example.com")).thenReturn(Optional.of(user("user-1")));
        when(repo.findByUserId("user-1")).thenReturn(Optional.of(connection("user-1", "tg-1", "errly_user")));

        GetTelegramConnectionSummaryUseCase.Output output =
                useCase.execute(new GetTelegramConnectionSummaryUseCase.Input("user@example.com"));

        assertThat(output).isEqualTo(new GetTelegramConnectionSummaryUseCase.Output("tg-1", "errly_user"));
    }

    @Test
    void returnsNullWhenTelegramConnectionDoesNotExist() {
        when(userRepo.findByEmail("user@example.com")).thenReturn(Optional.of(user("user-1")));
        when(repo.findByUserId("user-1")).thenReturn(Optional.empty());

        GetTelegramConnectionSummaryUseCase.Output output =
                useCase.execute(new GetTelegramConnectionSummaryUseCase.Input("user@example.com"));

        assertThat(output).isNull();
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

    private TelegramConnection connection(String userId, String telegramUserId, String telegramUsername) {
        TelegramConnection connection = new TelegramConnection();
        connection.setUserId(userId);
        connection.setTelegramUserId(telegramUserId);
        connection.setTelegramUsername(telegramUsername);
        return connection;
    }
}

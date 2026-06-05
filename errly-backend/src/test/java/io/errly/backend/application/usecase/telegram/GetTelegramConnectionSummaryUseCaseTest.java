package io.errly.backend.application.usecase.telegram;

import io.errly.backend.domain.TelegramConnection;
import io.errly.backend.domain.User;
import io.errly.backend.domain.port.TelegramConnectionRepositoryPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import io.errly.backend.infrastructure.telegram.TelegramApiClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class GetTelegramConnectionSummaryUseCaseTest {

    UserRepositoryPort userRepo;
    TelegramConnectionRepositoryPort repo;
    TelegramApiClient telegramApiClient;
    GetTelegramConnectionSummaryUseCase useCase;

    @BeforeEach
    void setUp() {
        userRepo = mock(UserRepositoryPort.class);
        repo = mock(TelegramConnectionRepositoryPort.class);
        telegramApiClient = mock(TelegramApiClient.class);
        useCase = new GetTelegramConnectionSummaryUseCase(userRepo, repo, telegramApiClient);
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
        when(telegramApiClient.findConnectionCandidate("errly-connect-user-1")).thenReturn(Optional.empty());

        GetTelegramConnectionSummaryUseCase.Output output =
                useCase.execute(new GetTelegramConnectionSummaryUseCase.Input("user@example.com"));

        assertThat(output).isNull();
    }

    @Test
    void synchronizesTelegramConnectionFromStartMessageWhenRepositoryIsEmpty() {
        when(userRepo.findByEmail("user@example.com")).thenReturn(Optional.of(user("user-1")));
        when(repo.findByUserId("user-1")).thenReturn(Optional.empty());
        when(telegramApiClient.findConnectionCandidate("errly-connect-user-1"))
                .thenReturn(Optional.of(new TelegramApiClient.ConnectionCandidate("1001", "errly_user", "1001")));

        GetTelegramConnectionSummaryUseCase.Output output =
                useCase.execute(new GetTelegramConnectionSummaryUseCase.Input("user@example.com"));

        assertThat(output).isEqualTo(new GetTelegramConnectionSummaryUseCase.Output("1001", "errly_user"));
        verify(repo).save(argThat(connection ->
                "user-1".equals(connection.getUserId())
                        && "1001".equals(connection.getTelegramUserId())
                        && "errly_user".equals(connection.getTelegramUsername())
                        && "1001".equals(connection.getLastSeenChatId())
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

    private TelegramConnection connection(String userId, String telegramUserId, String telegramUsername) {
        TelegramConnection connection = new TelegramConnection();
        connection.setUserId(userId);
        connection.setTelegramUserId(telegramUserId);
        connection.setTelegramUsername(telegramUsername);
        return connection;
    }
}

package io.errly.backend.application.usecase.telegram;

import io.errly.backend.domain.TelegramConnection;
import io.errly.backend.domain.User;
import io.errly.backend.domain.port.TelegramConnectionRepositoryPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import io.errly.backend.infrastructure.telegram.TelegramApiClient;
import io.errly.backend.infrastructure.telegram.TelegramProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestTemplate;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ListTelegramDestinationsUseCaseTest {

    UserRepositoryPort userRepo;
    TelegramConnectionRepositoryPort repo;
    TelegramApiClient telegramApiClient;
    ListTelegramDestinationsUseCase useCase;

    @BeforeEach
    void setUp() {
        userRepo = mock(UserRepositoryPort.class);
        repo = mock(TelegramConnectionRepositoryPort.class);
        telegramApiClient = mock(TelegramApiClient.class);
        useCase = new ListTelegramDestinationsUseCase(userRepo, repo, telegramApiClient);
    }

    @Test
    void listsDestinationsFromConnectedTelegramAccount() {
        when(userRepo.findByEmail("user@example.com")).thenReturn(Optional.of(user("user-1")));
        when(repo.findByUserId("user-1")).thenReturn(Optional.of(connection("user-1", "tg-1", "errly_user")));
        when(telegramApiClient.listDestinations("tg-1")).thenReturn(List.of(
                new TelegramApiClient.Destination("chat-1", "Backend Alerts", "group"),
                new TelegramApiClient.Destination("chat-2", "SRE Direct", "private")
        ));

        ListTelegramDestinationsUseCase.Output output =
                useCase.execute(new ListTelegramDestinationsUseCase.Input("user@example.com"));

        assertThat(output.destinations())
                .extracting(ListTelegramDestinationsUseCase.Destination::id,
                        ListTelegramDestinationsUseCase.Destination::title,
                        ListTelegramDestinationsUseCase.Destination::type)
                .containsExactly(
                        tuple("chat-1", "Backend Alerts", "group"),
                        tuple("chat-2", "SRE Direct", "private")
                );
    }

    @Test
    void requiresExistingTelegramConnection() {
        when(userRepo.findByEmail("user@example.com")).thenReturn(Optional.of(user("user-1")));
        when(repo.findByUserId("user-1")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> useCase.execute(new ListTelegramDestinationsUseCase.Input("user@example.com")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Telegram connection not found");
    }

    @Test
    void telegramApiClientDoesNotCallExternalServiceWhenDisabled() {
        RestTemplate restTemplate = mock(RestTemplate.class);
        TelegramProperties properties = new TelegramProperties(false, "bot-token", "errly_bot", "https://telegram.test");
        TelegramApiClient client = new TelegramApiClient(restTemplate, properties);

        assertThat(client.listDestinations("tg-1")).isEmpty();

        verifyNoInteractions(restTemplate);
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

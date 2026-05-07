package io.errly.backend.application.usecase.discord;

import io.errly.backend.domain.DiscordConnection;
import io.errly.backend.domain.User;
import io.errly.backend.domain.port.DiscordConnectionRepositoryPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import io.errly.backend.infrastructure.discord.DiscordApiClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class HandleDiscordOAuthCallbackUseCaseTest {

    UserRepositoryPort userRepo;
    DiscordConnectionRepositoryPort repo;
    DiscordApiClient discordApiClient;
    HandleDiscordOAuthCallbackUseCase useCase;

    @BeforeEach
    void setUp() {
        userRepo = mock(UserRepositoryPort.class);
        repo = mock(DiscordConnectionRepositoryPort.class);
        discordApiClient = mock(DiscordApiClient.class);
        useCase = new HandleDiscordOAuthCallbackUseCase(userRepo, repo, discordApiClient);
    }

    @Test
    void storesDiscordConnectionOnOAuthCallback() {
        when(userRepo.findByEmail("user@example.com")).thenReturn(Optional.of(user("user-1")));
        when(repo.findByUserId("user-1")).thenReturn(Optional.empty());
        when(discordApiClient.exchangeOAuthCode("code-123")).thenReturn(
                new DiscordApiClient.TokenResponse("access-1", "refresh-1", "Bearer", "identify guilds")
        );
        when(discordApiClient.fetchCurrentUser("access-1")).thenReturn(
                new DiscordApiClient.DiscordUser("discord-user-1", "errly-dev")
        );

        useCase.execute(new HandleDiscordOAuthCallbackUseCase.Input("user@example.com", "code-123"));

        verify(repo).save(argThat(connection ->
                "user-1".equals(connection.getUserId())
                        && "discord-user-1".equals(connection.getDiscordUserId())
                        && "access-1".equals(connection.getAccessToken())
                        && "refresh-1".equals(connection.getRefreshToken())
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

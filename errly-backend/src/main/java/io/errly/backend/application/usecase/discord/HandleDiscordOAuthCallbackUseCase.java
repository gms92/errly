package io.errly.backend.application.usecase.discord;

import io.errly.backend.domain.DiscordConnection;
import io.errly.backend.domain.User;
import io.errly.backend.domain.port.DiscordConnectionRepositoryPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import io.errly.backend.infrastructure.discord.DiscordApiClient;
import org.springframework.stereotype.Component;

import java.time.Instant;

@Component
public class HandleDiscordOAuthCallbackUseCase {

    private final UserRepositoryPort userRepo;
    private final DiscordConnectionRepositoryPort repo;
    private final DiscordApiClient discordApiClient;

    public HandleDiscordOAuthCallbackUseCase(UserRepositoryPort userRepo,
                                             DiscordConnectionRepositoryPort repo,
                                             DiscordApiClient discordApiClient) {
        this.userRepo = userRepo;
        this.repo = repo;
        this.discordApiClient = discordApiClient;
    }

    public record Input(String userEmail, String code) {}
    public record Output(String username) {}

    public Output execute(Input input) {
        User user = userRepo.findByEmail(input.userEmail()).orElseThrow();
        DiscordApiClient.TokenResponse token = discordApiClient.exchangeOAuthCode(input.code());
        DiscordApiClient.DiscordUser discordUser = discordApiClient.fetchCurrentUser(token.accessToken());

        DiscordConnection connection = repo.findByUserId(user.getId()).orElseGet(DiscordConnection::new);
        connection.setUserId(user.getId());
        connection.setDiscordUserId(discordUser.id());
        connection.setUsername(discordUser.username());
        connection.setAccessToken(token.accessToken());
        connection.setRefreshToken(token.refreshToken());
        connection.setTokenType(token.tokenType());
        connection.setScope(token.scope());
        if (connection.getConnectedAt() == null) {
            connection.setConnectedAt(Instant.now());
        }
        connection.setUpdatedAt(Instant.now());
        repo.save(connection);
        return new Output(discordUser.username());
    }
}

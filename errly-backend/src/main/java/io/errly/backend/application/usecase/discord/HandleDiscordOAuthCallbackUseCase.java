package io.errly.backend.application.usecase.discord;

import io.errly.backend.domain.DiscordConnection;
import io.errly.backend.domain.User;
import io.errly.backend.domain.port.DiscordConnectionRepositoryPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import io.errly.backend.infrastructure.discord.DiscordApiClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Instant;

@Component
public class HandleDiscordOAuthCallbackUseCase {

    private static final Logger log = LoggerFactory.getLogger(HandleDiscordOAuthCallbackUseCase.class);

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
        log.info("Handling Discord oauth callback userEmail={} codePresent={}", input.userEmail(), !input.code().isBlank());
        User user = userRepo.findByEmail(input.userEmail()).orElseThrow();
        log.info("Discord oauth user resolved userEmail={} userId={}", input.userEmail(), user.getId());
        DiscordApiClient.TokenResponse token = discordApiClient.exchangeOAuthCode(input.code());
        log.info("Discord oauth token exchange completed userId={} tokenType={} scopes={}",
                user.getId(), token.tokenType(), token.scope());
        DiscordApiClient.DiscordUser discordUser = discordApiClient.fetchCurrentUser(token.accessToken());
        log.info("Discord current user fetched userId={} discordUserId={} username={}",
                user.getId(), discordUser.id(), discordUser.username());

        DiscordConnection connection = repo.findByUserId(user.getId()).orElseGet(DiscordConnection::new);
        boolean existingConnection = connection.getId() != null;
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
        log.info("Discord connection persisted userId={} discordUserId={} username={} existingConnection={}",
                user.getId(), discordUser.id(), discordUser.username(), existingConnection);
        return new Output(discordUser.username());
    }
}

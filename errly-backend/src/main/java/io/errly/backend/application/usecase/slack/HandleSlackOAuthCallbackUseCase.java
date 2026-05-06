package io.errly.backend.application.usecase.slack;

import io.errly.backend.domain.SlackWorkspaceConnection;
import io.errly.backend.domain.User;
import io.errly.backend.domain.port.SlackWorkspaceConnectionRepositoryPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import io.errly.backend.infrastructure.slack.SlackApiClient;
import org.springframework.stereotype.Component;

import java.time.Instant;

@Component
public class HandleSlackOAuthCallbackUseCase {

    private final UserRepositoryPort userRepo;
    private final SlackWorkspaceConnectionRepositoryPort repo;
    private final SlackApiClient slackApiClient;

    public HandleSlackOAuthCallbackUseCase(UserRepositoryPort userRepo,
                                           SlackWorkspaceConnectionRepositoryPort repo,
                                           SlackApiClient slackApiClient) {
        this.userRepo = userRepo;
        this.repo = repo;
        this.slackApiClient = slackApiClient;
    }

    public record Input(String userEmail, String code) {}
    public record Output(String teamName) {}

    public Output execute(Input input) {
        User user = userRepo.findByEmail(input.userEmail()).orElseThrow();
        SlackApiClient.OAuthExchange exchange = slackApiClient.exchangeOAuthCode(input.code());

        SlackWorkspaceConnection connection = repo.findByUserId(user.getId()).orElseGet(SlackWorkspaceConnection::new);
        connection.setUserId(user.getId());
        connection.setSlackTeamId(exchange.teamId());
        connection.setSlackTeamName(exchange.teamName());
        connection.setBotAccessToken(exchange.botAccessToken());
        connection.setBotUserId(exchange.botUserId());
        if (connection.getInstalledAt() == null) {
            connection.setInstalledAt(Instant.now());
        }
        connection.setUpdatedAt(Instant.now());
        repo.save(connection);
        return new Output(exchange.teamName());
    }
}

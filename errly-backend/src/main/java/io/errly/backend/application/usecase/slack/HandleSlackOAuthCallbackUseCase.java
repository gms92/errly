package io.errly.backend.application.usecase.slack;

import io.errly.backend.domain.SlackWorkspaceConnection;
import io.errly.backend.domain.User;
import io.errly.backend.domain.port.SlackWorkspaceConnectionRepositoryPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import io.errly.backend.infrastructure.slack.SlackApiClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Instant;

@Component
public class HandleSlackOAuthCallbackUseCase {

    private static final Logger log = LoggerFactory.getLogger(HandleSlackOAuthCallbackUseCase.class);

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
        log.info("Handling Slack oauth callback userEmail={} codePresent={}", input.userEmail(), !input.code().isBlank());
        User user = userRepo.findByEmail(input.userEmail()).orElseThrow();
        log.info("Slack oauth user resolved userEmail={} userId={}", input.userEmail(), user.getId());
        SlackApiClient.OAuthExchange exchange = slackApiClient.exchangeOAuthCode(input.code());
        log.info("Slack oauth exchange completed userId={} teamId={} teamName={} botUserId={}",
                user.getId(), exchange.teamId(), exchange.teamName(), exchange.botUserId());

        SlackWorkspaceConnection connection = repo.findByUserId(user.getId()).orElseGet(SlackWorkspaceConnection::new);
        boolean existingConnection = connection.getId() != null;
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
        log.info("Slack workspace connection persisted userId={} teamId={} teamName={} existingConnection={}",
                user.getId(), exchange.teamId(), exchange.teamName(), existingConnection);
        return new Output(exchange.teamName());
    }
}

package io.errly.backend.application.usecase.slack;

import io.errly.backend.domain.SlackWorkspaceConnection;
import io.errly.backend.domain.User;
import io.errly.backend.domain.port.SlackWorkspaceConnectionRepositoryPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import io.errly.backend.infrastructure.slack.SlackApiClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class ListSlackChannelsUseCase {

    private static final Logger log = LoggerFactory.getLogger(ListSlackChannelsUseCase.class);

    private final UserRepositoryPort userRepo;
    private final SlackWorkspaceConnectionRepositoryPort repo;
    private final SlackApiClient slackApiClient;

    public ListSlackChannelsUseCase(UserRepositoryPort userRepo,
                                    SlackWorkspaceConnectionRepositoryPort repo,
                                    SlackApiClient slackApiClient) {
        this.userRepo = userRepo;
        this.repo = repo;
        this.slackApiClient = slackApiClient;
    }

    public record Input(String userEmail) {}
    public record Channel(String id, String name) {}
    public record Output(List<Channel> channels) {}

    public Output execute(Input input) {
        log.info("Listing Slack channels userEmail={}", input.userEmail());
        User user = userRepo.findByEmail(input.userEmail()).orElseThrow();
        SlackWorkspaceConnection connection = repo.findByUserId(user.getId())
                .orElseThrow(() -> new IllegalStateException("Slack workspace not connected"));
        log.info("Slack workspace connection found for listing userId={} teamId={} teamName={}",
                user.getId(), connection.getSlackTeamId(), connection.getSlackTeamName());

        List<Channel> channels = slackApiClient.listChannels(connection.getBotAccessToken()).stream()
                .map(channel -> new Channel(channel.id(), channel.name()))
                .toList();
        log.info("Slack channels listed userId={} teamId={} channelCount={}",
                user.getId(), connection.getSlackTeamId(), channels.size());
        return new Output(channels);
    }
}

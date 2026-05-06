package io.errly.backend.application.usecase.slack;

import io.errly.backend.domain.SlackWorkspaceConnection;
import io.errly.backend.domain.User;
import io.errly.backend.domain.port.SlackWorkspaceConnectionRepositoryPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import io.errly.backend.infrastructure.slack.SlackApiClient;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class ListSlackChannelsUseCase {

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
        User user = userRepo.findByEmail(input.userEmail()).orElseThrow();
        SlackWorkspaceConnection connection = repo.findByUserId(user.getId())
                .orElseThrow(() -> new IllegalStateException("Slack workspace not connected"));

        List<Channel> channels = slackApiClient.listChannels(connection.getBotAccessToken()).stream()
                .map(channel -> new Channel(channel.id(), channel.name()))
                .toList();
        return new Output(channels);
    }
}

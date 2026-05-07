package io.errly.backend.application.usecase.discord;

import io.errly.backend.domain.DiscordConnection;
import io.errly.backend.domain.User;
import io.errly.backend.domain.port.DiscordConnectionRepositoryPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import io.errly.backend.infrastructure.discord.DiscordApiClient;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class ListDiscordChannelsUseCase {

    private final UserRepositoryPort userRepo;
    private final DiscordConnectionRepositoryPort repo;
    private final DiscordApiClient discordApiClient;

    public ListDiscordChannelsUseCase(UserRepositoryPort userRepo,
                                      DiscordConnectionRepositoryPort repo,
                                      DiscordApiClient discordApiClient) {
        this.userRepo = userRepo;
        this.repo = repo;
        this.discordApiClient = discordApiClient;
    }

    public record Input(String userEmail, String guildId) {}
    public record Channel(String id, String name) {}
    public record Output(List<Channel> channels) {}

    public Output execute(Input input) {
        User user = userRepo.findByEmail(input.userEmail()).orElseThrow();
        DiscordConnection connection = repo.findByUserId(user.getId())
                .orElseThrow(() -> new IllegalStateException("Discord connection not found"));

        List<Channel> channels = discordApiClient.listGuildChannels(connection.getAccessToken(), input.guildId()).stream()
                .filter(channel -> channel.type() == 0)
                .map(channel -> new Channel(channel.id(), channel.name()))
                .toList();
        return new Output(channels);
    }
}

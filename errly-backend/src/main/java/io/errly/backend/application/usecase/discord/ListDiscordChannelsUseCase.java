package io.errly.backend.application.usecase.discord;

import io.errly.backend.domain.DiscordConnection;
import io.errly.backend.domain.User;
import io.errly.backend.domain.port.DiscordConnectionRepositoryPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import io.errly.backend.infrastructure.discord.DiscordApiClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class ListDiscordChannelsUseCase {

    private static final Logger log = LoggerFactory.getLogger(ListDiscordChannelsUseCase.class);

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
        log.info("Listing Discord channels userEmail={} guildId={}", input.userEmail(), input.guildId());
        User user = userRepo.findByEmail(input.userEmail()).orElseThrow();
        DiscordConnection connection = repo.findByUserId(user.getId())
                .orElseThrow(() -> new IllegalStateException("Discord connection not found"));
        log.info("Discord connection found for channel listing userId={} discordUserId={} guildId={}",
                user.getId(), connection.getDiscordUserId(), input.guildId());

        List<Channel> channels = discordApiClient.listGuildChannels(connection.getAccessToken(), input.guildId()).stream()
                .filter(channel -> channel.type() == 0)
                .map(channel -> new Channel(channel.id(), channel.name()))
                .toList();
        log.info("Discord channels listed userId={} discordUserId={} guildId={} channelCount={}",
                user.getId(), connection.getDiscordUserId(), input.guildId(), channels.size());
        return new Output(channels);
    }
}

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
public class ListDiscordGuildsUseCase {

    private static final Logger log = LoggerFactory.getLogger(ListDiscordGuildsUseCase.class);

    private final UserRepositoryPort userRepo;
    private final DiscordConnectionRepositoryPort repo;
    private final DiscordApiClient discordApiClient;

    public ListDiscordGuildsUseCase(UserRepositoryPort userRepo,
                                    DiscordConnectionRepositoryPort repo,
                                    DiscordApiClient discordApiClient) {
        this.userRepo = userRepo;
        this.repo = repo;
        this.discordApiClient = discordApiClient;
    }

    public record Input(String userEmail) {}
    public record Guild(String id, String name) {}
    public record Output(List<Guild> guilds) {}

    public Output execute(Input input) {
        log.info("Listing Discord guilds userEmail={}", input.userEmail());
        User user = userRepo.findByEmail(input.userEmail()).orElseThrow();
        DiscordConnection connection = repo.findByUserId(user.getId())
                .orElseThrow(() -> new IllegalStateException("Discord connection not found"));
        log.info("Discord connection found for guild listing userId={} discordUserId={} username={}",
                user.getId(), connection.getDiscordUserId(), connection.getUsername());

        List<Guild> guilds = discordApiClient.listGuilds(connection.getAccessToken()).stream()
                .map(guild -> new Guild(guild.id(), guild.name()))
                .toList();
        log.info("Discord guilds listed userId={} discordUserId={} guildCount={}",
                user.getId(), connection.getDiscordUserId(), guilds.size());
        return new Output(guilds);
    }
}

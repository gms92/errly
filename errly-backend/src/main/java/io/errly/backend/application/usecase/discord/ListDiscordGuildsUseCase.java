package io.errly.backend.application.usecase.discord;

import io.errly.backend.domain.DiscordConnection;
import io.errly.backend.domain.User;
import io.errly.backend.domain.port.DiscordConnectionRepositoryPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import io.errly.backend.infrastructure.discord.DiscordApiClient;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class ListDiscordGuildsUseCase {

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
        User user = userRepo.findByEmail(input.userEmail()).orElseThrow();
        DiscordConnection connection = repo.findByUserId(user.getId())
                .orElseThrow(() -> new IllegalStateException("Discord connection not found"));

        List<Guild> guilds = discordApiClient.listGuilds(connection.getAccessToken()).stream()
                .map(guild -> new Guild(guild.id(), guild.name()))
                .toList();
        return new Output(guilds);
    }
}

package io.errly.backend.application.usecase.discord;

import io.errly.backend.domain.User;
import io.errly.backend.domain.port.DiscordConnectionRepositoryPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import org.springframework.stereotype.Component;

@Component
public class GetDiscordConnectionSummaryUseCase {

    private final UserRepositoryPort userRepo;
    private final DiscordConnectionRepositoryPort repo;

    public GetDiscordConnectionSummaryUseCase(UserRepositoryPort userRepo,
                                              DiscordConnectionRepositoryPort repo) {
        this.userRepo = userRepo;
        this.repo = repo;
    }

    public record Input(String userEmail) {}
    public record Output(String discordUserId, String username) {}

    public Output execute(Input input) {
        User user = userRepo.findByEmail(input.userEmail()).orElseThrow();
        return repo.findByUserId(user.getId())
                .map(connection -> new Output(connection.getDiscordUserId(), connection.getUsername()))
                .orElse(null);
    }
}

package io.errly.backend.application.usecase.discord;

import io.errly.backend.domain.User;
import io.errly.backend.domain.port.DiscordConnectionRepositoryPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import org.springframework.stereotype.Component;

@Component
public class DisconnectDiscordConnectionUseCase {

    private final UserRepositoryPort userRepo;
    private final DiscordConnectionRepositoryPort repo;

    public DisconnectDiscordConnectionUseCase(UserRepositoryPort userRepo,
                                              DiscordConnectionRepositoryPort repo) {
        this.userRepo = userRepo;
        this.repo = repo;
    }

    public record Input(String userEmail) {}

    public void execute(Input input) {
        User user = userRepo.findByEmail(input.userEmail()).orElseThrow();
        repo.findByUserId(user.getId()).ifPresent(repo::delete);
    }
}

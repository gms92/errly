package io.errly.backend.application.usecase.discord;

import io.errly.backend.domain.User;
import io.errly.backend.domain.port.DiscordConnectionRepositoryPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class DisconnectDiscordConnectionUseCase {

    private static final Logger log = LoggerFactory.getLogger(DisconnectDiscordConnectionUseCase.class);

    private final UserRepositoryPort userRepo;
    private final DiscordConnectionRepositoryPort repo;

    public DisconnectDiscordConnectionUseCase(UserRepositoryPort userRepo,
                                              DiscordConnectionRepositoryPort repo) {
        this.userRepo = userRepo;
        this.repo = repo;
    }

    public record Input(String userEmail) {}

    public void execute(Input input) {
        log.info("Disconnecting Discord connection userEmail={}", input.userEmail());
        User user = userRepo.findByEmail(input.userEmail()).orElseThrow();
        repo.findByUserId(user.getId()).ifPresentOrElse(connection -> {
            log.info("Discord connection found for disconnect userId={} discordUserId={} username={}",
                    user.getId(), connection.getDiscordUserId(), connection.getUsername());
            repo.delete(connection);
            log.info("Discord connection disconnected userId={} discordUserId={}",
                    user.getId(), connection.getDiscordUserId());
        }, () -> log.info("Discord connection already absent for disconnect userId={} userEmail={}",
                user.getId(), input.userEmail()));
    }
}

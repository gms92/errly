package io.errly.backend.application.usecase.discord;

import io.errly.backend.domain.User;
import io.errly.backend.domain.port.DiscordConnectionRepositoryPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class GetDiscordConnectionSummaryUseCase {

    private static final Logger log = LoggerFactory.getLogger(GetDiscordConnectionSummaryUseCase.class);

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
        log.info("Resolving Discord connection summary userEmail={}", input.userEmail());
        User user = userRepo.findByEmail(input.userEmail()).orElseThrow();
        Output output = repo.findByUserId(user.getId())
                .map(connection -> new Output(connection.getDiscordUserId(), connection.getUsername()))
                .orElse(null);
        if (output == null) {
            log.info("Discord connection summary missing userId={} userEmail={}", user.getId(), input.userEmail());
        } else {
            log.info("Discord connection summary resolved userId={} discordUserId={} username={}",
                    user.getId(), output.discordUserId(), output.username());
        }
        return output;
    }
}

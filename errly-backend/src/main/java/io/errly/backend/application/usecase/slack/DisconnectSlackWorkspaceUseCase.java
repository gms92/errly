package io.errly.backend.application.usecase.slack;

import io.errly.backend.domain.User;
import io.errly.backend.domain.port.SlackWorkspaceConnectionRepositoryPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class DisconnectSlackWorkspaceUseCase {

    private static final Logger log = LoggerFactory.getLogger(DisconnectSlackWorkspaceUseCase.class);

    private final UserRepositoryPort userRepo;
    private final SlackWorkspaceConnectionRepositoryPort repo;

    public DisconnectSlackWorkspaceUseCase(UserRepositoryPort userRepo,
                                           SlackWorkspaceConnectionRepositoryPort repo) {
        this.userRepo = userRepo;
        this.repo = repo;
    }

    public record Input(String userEmail) {}

    public void execute(Input input) {
        log.info("Disconnecting Slack workspace userEmail={}", input.userEmail());
        User user = userRepo.findByEmail(input.userEmail()).orElseThrow();
        repo.deleteByUserId(user.getId());
        log.info("Slack workspace disconnected userId={} userEmail={}", user.getId(), input.userEmail());
    }
}

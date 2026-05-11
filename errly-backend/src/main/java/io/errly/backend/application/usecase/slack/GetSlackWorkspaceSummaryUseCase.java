package io.errly.backend.application.usecase.slack;

import io.errly.backend.domain.User;
import io.errly.backend.domain.port.SlackWorkspaceConnectionRepositoryPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class GetSlackWorkspaceSummaryUseCase {

    private static final Logger log = LoggerFactory.getLogger(GetSlackWorkspaceSummaryUseCase.class);

    private final UserRepositoryPort userRepo;
    private final SlackWorkspaceConnectionRepositoryPort repo;

    public GetSlackWorkspaceSummaryUseCase(UserRepositoryPort userRepo,
                                           SlackWorkspaceConnectionRepositoryPort repo) {
        this.userRepo = userRepo;
        this.repo = repo;
    }

    public record Input(String userEmail) {}
    public record Output(String teamId, String teamName) {}

    public Output execute(Input input) {
        log.info("Resolving Slack workspace summary userEmail={}", input.userEmail());
        User user = userRepo.findByEmail(input.userEmail()).orElseThrow();
        Output output = repo.findByUserId(user.getId())
                .map(connection -> new Output(connection.getSlackTeamId(), connection.getSlackTeamName()))
                .orElse(null);
        if (output == null) {
            log.info("Slack workspace summary missing userId={} userEmail={}", user.getId(), input.userEmail());
        } else {
            log.info("Slack workspace summary resolved userId={} teamId={} teamName={}",
                    user.getId(), output.teamId(), output.teamName());
        }
        return output;
    }
}

package io.errly.backend.application.usecase.slack;

import io.errly.backend.domain.User;
import io.errly.backend.domain.port.SlackWorkspaceConnectionRepositoryPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import org.springframework.stereotype.Component;

@Component
public class GetSlackWorkspaceSummaryUseCase {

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
        User user = userRepo.findByEmail(input.userEmail()).orElseThrow();
        return repo.findByUserId(user.getId())
                .map(connection -> new Output(connection.getSlackTeamId(), connection.getSlackTeamName()))
                .orElse(null);
    }
}

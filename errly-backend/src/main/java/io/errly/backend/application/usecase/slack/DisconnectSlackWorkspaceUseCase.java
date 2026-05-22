package io.errly.backend.application.usecase.slack;

import io.errly.backend.domain.Project;
import io.errly.backend.domain.User;
import io.errly.backend.domain.port.ProjectRepositoryPort;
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
    private final ProjectRepositoryPort projectRepository;

    public DisconnectSlackWorkspaceUseCase(UserRepositoryPort userRepo,
                                           SlackWorkspaceConnectionRepositoryPort repo,
                                           ProjectRepositoryPort projectRepository) {
        this.userRepo = userRepo;
        this.repo = repo;
        this.projectRepository = projectRepository;
    }

    public record Input(String userEmail) {}

    public void execute(Input input) {
        log.info("Disconnecting Slack workspace userEmail={}", input.userEmail());
        User user = userRepo.findByEmail(input.userEmail()).orElseThrow();
        clearSlackConfiguration(user.getId());
        repo.deleteByUserId(user.getId());
        log.info("Slack workspace disconnected userId={} userEmail={}", user.getId(), input.userEmail());
    }

    private void clearSlackConfiguration(String userId) {
        for (Project project : projectRepository.findByUserId(userId)) {
            if (!project.isSlackAlertsEnabled()
                    && project.getSlackChannelId() == null
                    && project.getSlackChannelName() == null) {
                continue;
            }
            project.setSlackAlertsEnabled(false);
            project.setSlackChannelId(null);
            project.setSlackChannelName(null);
            projectRepository.save(project);
        }
    }
}

package io.errly.backend.application.usecase.discord;

import io.errly.backend.domain.Project;
import io.errly.backend.domain.User;
import io.errly.backend.domain.port.ProjectRepositoryPort;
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
    private final ProjectRepositoryPort projectRepository;

    public DisconnectDiscordConnectionUseCase(UserRepositoryPort userRepo,
                                              DiscordConnectionRepositoryPort repo,
                                              ProjectRepositoryPort projectRepository) {
        this.userRepo = userRepo;
        this.repo = repo;
        this.projectRepository = projectRepository;
    }

    public record Input(String userEmail) {}

    public void execute(Input input) {
        log.info("Disconnecting Discord connection userEmail={}", input.userEmail());
        User user = userRepo.findByEmail(input.userEmail()).orElseThrow();
        clearDiscordConfiguration(user.getId());
        repo.findByUserId(user.getId()).ifPresentOrElse(connection -> {
            log.info("Discord connection found for disconnect userId={} discordUserId={} username={}",
                    user.getId(), connection.getDiscordUserId(), connection.getUsername());
            repo.delete(connection);
            log.info("Discord connection disconnected userId={} discordUserId={}",
                    user.getId(), connection.getDiscordUserId());
        }, () -> log.info("Discord connection already absent for disconnect userId={} userEmail={}",
                user.getId(), input.userEmail()));
    }

    private void clearDiscordConfiguration(String userId) {
        for (Project project : projectRepository.findByUserId(userId)) {
            if (!project.isDiscordAlertsEnabled()
                    && project.getDiscordGuildId() == null
                    && project.getDiscordGuildName() == null
                    && project.getDiscordChannelId() == null
                    && project.getDiscordChannelName() == null) {
                continue;
            }
            project.setDiscordAlertsEnabled(false);
            project.setDiscordGuildId(null);
            project.setDiscordGuildName(null);
            project.setDiscordChannelId(null);
            project.setDiscordChannelName(null);
            projectRepository.save(project);
        }
    }
}

package io.errly.backend.application.usecase.alert;

import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.Project;
import io.errly.backend.domain.port.ProjectRepositoryPort;
import io.errly.backend.infrastructure.alert.AlertRateLimiter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
public class SendNewErrorAlertUseCase {

    private static final Logger log = LoggerFactory.getLogger(SendNewErrorAlertUseCase.class);

    private final ProjectRepositoryPort projectRepo;
    private final ProjectAlertNotifier notifier;
    private final AlertRateLimiter rateLimiter;

    public SendNewErrorAlertUseCase(ProjectRepositoryPort projectRepo,
                                    ProjectAlertNotifier notifier,
                                    AlertRateLimiter rateLimiter) {
        this.projectRepo = projectRepo;
        this.notifier = notifier;
        this.rateLimiter = rateLimiter;
    }

    public record Input(String projectId, ErrorDocument error) {}
    public record Output() {}

    public Output execute(Input input) {
        Optional<Project> projectOpt = projectRepo.findByIdWithAlertEmails(input.projectId());
        if (projectOpt.isEmpty()) {
            log.debug("ALERT new-error skipped: project not found projectId={}", input.projectId());
            return new Output();
        }

        Project project = projectOpt.get();
        if (!hasAnyDestination(project)) {
            log.debug("ALERT new-error skipped: no configured destinations projectId={}", input.projectId());
            return new Output();
        }

        if (!rateLimiter.tryAcquire(input.projectId())) {
            log.debug("ALERT new-error skipped: rate-limited projectId={}", input.projectId());
            return new Output();
        }

        log.debug("ALERT new-error sent: projectId={} docId={}", input.projectId(), input.error().getId());
        notifier.notifyNewError(project, input.error());
        return new Output();
    }

    private boolean hasAnyDestination(Project project) {
        return (project.isAlertEmailsEnabled() && !project.getAlertEmails().isEmpty())
                || (project.isSlackAlertsEnabled() && project.getSlackChannelId() != null && !project.getSlackChannelId().isBlank())
                || (project.isDiscordAlertsEnabled() && project.getDiscordChannelId() != null && !project.getDiscordChannelId().isBlank());
    }
}

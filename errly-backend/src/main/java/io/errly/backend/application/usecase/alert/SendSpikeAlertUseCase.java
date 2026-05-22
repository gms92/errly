package io.errly.backend.application.usecase.alert;

import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.Project;
import io.errly.backend.domain.port.ErrorDocumentRepositoryPort;
import io.errly.backend.domain.port.ProjectRepositoryPort;
import io.errly.backend.infrastructure.alert.AlertRateLimiter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

@Component
public class SendSpikeAlertUseCase {

    private static final Logger log = LoggerFactory.getLogger(SendSpikeAlertUseCase.class);

    private static final Duration SPIKE_COOLDOWN = Duration.ofMinutes(30);

    private final ProjectRepositoryPort projectRepo;
    private final ErrorDocumentRepositoryPort errorRepo;
    private final ProjectAlertNotifier notifier;
    private final AlertRateLimiter rateLimiter;

    public SendSpikeAlertUseCase(ProjectRepositoryPort projectRepo,
                                 ErrorDocumentRepositoryPort errorRepo,
                                 ProjectAlertNotifier notifier,
                                 AlertRateLimiter rateLimiter) {
        this.projectRepo = projectRepo;
        this.errorRepo = errorRepo;
        this.notifier = notifier;
        this.rateLimiter = rateLimiter;
    }

    public record Input(String projectId, ErrorDocument error) {}
    public record Output() {}

    public Output execute(Input input) {
        Optional<Project> projectOpt = projectRepo.findByIdWithAlertEmails(input.projectId());
        if (projectOpt.isEmpty()) {
            log.debug("ALERT spike skipped: project not found projectId={}", input.projectId());
            return new Output();
        }

        Project project = projectOpt.get();
        if (!hasAnyDestination(project)) {
            log.debug("ALERT spike skipped: no configured destinations projectId={}", input.projectId());
            return new Output();
        }

        Instant lastAlert = input.error().getLastSpikeAlertAt();
        if (lastAlert != null && Duration.between(lastAlert, Instant.now()).compareTo(SPIKE_COOLDOWN) < 0) {
            log.debug("ALERT spike skipped: cooldown active docId={} lastAlert={}", input.error().getId(), lastAlert);
            return new Output();
        }

        if (!rateLimiter.tryAcquire(input.projectId())) {
            log.debug("ALERT spike skipped: rate-limited projectId={}", input.projectId());
            return new Output();
        }

        log.debug("ALERT spike sent: projectId={} docId={}", input.projectId(), input.error().getId());
        notifier.notifySpike(project, input.error());
        input.error().setLastSpikeAlertAt(Instant.now());
        errorRepo.save(input.error());
        return new Output();
    }

    private boolean hasAnyDestination(Project project) {
        return (project.isAlertEmailsEnabled() && !project.getAlertEmails().isEmpty())
                || (project.isSlackAlertsEnabled() && project.getSlackChannelId() != null && !project.getSlackChannelId().isBlank())
                || (project.isDiscordAlertsEnabled() && project.getDiscordChannelId() != null && !project.getDiscordChannelId().isBlank());
    }
}

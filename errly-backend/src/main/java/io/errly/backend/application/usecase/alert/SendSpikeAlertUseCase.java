package io.errly.backend.application.usecase.alert;

import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.Project;
import io.errly.backend.domain.port.EmailNotificationPort;
import io.errly.backend.domain.port.ErrorDocumentRepositoryPort;
import io.errly.backend.domain.port.ProjectRepositoryPort;
import io.errly.backend.infrastructure.alert.AlertRateLimiter;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

@Component
public class SendSpikeAlertUseCase {

    private static final Duration SPIKE_COOLDOWN = Duration.ofMinutes(30);

    private final ProjectRepositoryPort projectRepo;
    private final ErrorDocumentRepositoryPort errorRepo;
    private final EmailNotificationPort emailService;
    private final AlertRateLimiter rateLimiter;

    public SendSpikeAlertUseCase(ProjectRepositoryPort projectRepo,
                                 ErrorDocumentRepositoryPort errorRepo,
                                 EmailNotificationPort emailService,
                                 AlertRateLimiter rateLimiter) {
        this.projectRepo = projectRepo;
        this.errorRepo = errorRepo;
        this.emailService = emailService;
        this.rateLimiter = rateLimiter;
    }

    public record Input(String projectId, ErrorDocument error) {}
    public record Output() {}

    public Output execute(Input input) {
        Optional<Project> projectOpt = projectRepo.findById(input.projectId());
        if (projectOpt.isEmpty()) return new Output();

        Project project = projectOpt.get();
        if (!project.isAlertEmailsEnabled() || project.getAlertEmails().isEmpty()) return new Output();

        Instant lastAlert = input.error().getLastSpikeAlertAt();
        if (lastAlert != null && Duration.between(lastAlert, Instant.now()).compareTo(SPIKE_COOLDOWN) < 0) {
            return new Output();
        }

        if (!rateLimiter.tryAcquire(input.projectId())) return new Output();

        emailService.sendSpikeAlert(project, input.error());
        input.error().setLastSpikeAlertAt(Instant.now());
        errorRepo.save(input.error());
        return new Output();
    }
}

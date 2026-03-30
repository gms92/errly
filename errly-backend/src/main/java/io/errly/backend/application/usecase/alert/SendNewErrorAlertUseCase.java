package io.errly.backend.application.usecase.alert;

import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.Project;
import io.errly.backend.domain.port.EmailNotificationPort;
import io.errly.backend.domain.port.ProjectRepositoryPort;
import io.errly.backend.infrastructure.alert.AlertRateLimiter;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
public class SendNewErrorAlertUseCase {

    private final ProjectRepositoryPort projectRepo;
    private final EmailNotificationPort emailService;
    private final AlertRateLimiter rateLimiter;

    public SendNewErrorAlertUseCase(ProjectRepositoryPort projectRepo,
                                    EmailNotificationPort emailService,
                                    AlertRateLimiter rateLimiter) {
        this.projectRepo = projectRepo;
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

        if (!rateLimiter.tryAcquire(input.projectId())) return new Output();

        emailService.sendNewErrorAlert(project, input.error());
        return new Output();
    }
}

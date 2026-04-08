package io.errly.backend.application.usecase.alert;

import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.Project;
import io.errly.backend.domain.port.EmailNotificationPort;
import io.errly.backend.domain.port.ProjectRepositoryPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
public class SendResolvedReturnedAlertUseCase {

    private static final Logger log = LoggerFactory.getLogger(SendResolvedReturnedAlertUseCase.class);

    private final ProjectRepositoryPort projectRepo;
    private final EmailNotificationPort emailService;

    public SendResolvedReturnedAlertUseCase(ProjectRepositoryPort projectRepo,
                                             EmailNotificationPort emailService) {
        this.projectRepo = projectRepo;
        this.emailService = emailService;
    }

    public record Input(String projectId, ErrorDocument error) {}
    public record Output() {}

    public Output execute(Input input) {
        Optional<Project> projectOpt = projectRepo.findById(input.projectId());
        if (projectOpt.isEmpty()) {
            log.debug("ALERT resolved-returned skipped: project not found projectId={}", input.projectId());
            return new Output();
        }
        Project project = projectOpt.get();
        if (!project.isAlertEmailsEnabled() || project.getAlertEmails().isEmpty()) {
            log.debug("ALERT resolved-returned skipped: alerts disabled or no emails projectId={}", input.projectId());
            return new Output();
        }
        log.debug("ALERT resolved-returned sent: projectId={} docId={}", input.projectId(), input.error().getId());
        emailService.sendResolvedReturnedAlert(project, input.error());
        return new Output();
    }
}

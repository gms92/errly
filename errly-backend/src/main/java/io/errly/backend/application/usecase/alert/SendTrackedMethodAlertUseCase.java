package io.errly.backend.application.usecase.alert;

import io.errly.backend.domain.Project;
import io.errly.backend.domain.TrackedMethodDocument;
import io.errly.backend.domain.port.EmailNotificationPort;
import io.errly.backend.domain.port.ProjectRepositoryPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
public class SendTrackedMethodAlertUseCase {

    private static final Logger log = LoggerFactory.getLogger(SendTrackedMethodAlertUseCase.class);

    private final ProjectRepositoryPort projectRepo;
    private final EmailNotificationPort emailService;

    public SendTrackedMethodAlertUseCase(ProjectRepositoryPort projectRepo,
                                         EmailNotificationPort emailService) {
        this.projectRepo = projectRepo;
        this.emailService = emailService;
    }

    public record Input(String projectId, TrackedMethodDocument trackedMethod) {}
    public record Output() {}

    public Output execute(Input input) {
        Optional<Project> projectOpt = projectRepo.findById(input.projectId());
        if (projectOpt.isEmpty()) {
            log.debug("ALERT tracked-method skipped: project not found projectId={}", input.projectId());
            return new Output();
        }

        Project project = projectOpt.get();
        if (!project.isTrackedMethodAlertEmailsEnabled() || project.getAlertEmails().isEmpty()) {
            log.debug("ALERT tracked-method skipped: alerts disabled or no emails configured projectId={}", input.projectId());
            return new Output();
        }

        log.debug("ALERT tracked-method sent: projectId={} trackedMethodId={}", input.projectId(), input.trackedMethod().getId());
        emailService.sendTrackedMethodAlert(project, input.trackedMethod());
        return new Output();
    }
}

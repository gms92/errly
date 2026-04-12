package io.errly.backend.application.usecase.project;

import io.errly.backend.domain.Project;
import io.errly.backend.domain.port.ProjectRepositoryPort;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class UpdateAlertSettingsUseCase {

    private final ProjectRepositoryPort projectRepository;

    public UpdateAlertSettingsUseCase(ProjectRepositoryPort projectRepository) {
        this.projectRepository = projectRepository;
    }

    public record Input(String projectId, String requestingUserId, boolean alertsEnabled,
                        boolean trackedMethodAlertsEnabled, List<String> alertEmails) {}

    public void execute(Input input) {
        Project project = projectRepository.findById(input.projectId())
                .orElseThrow(() -> new IllegalArgumentException("Project not found: " + input.projectId()));

        if (!project.getUser().getId().equals(input.requestingUserId())) {
            throw new SecurityException("User does not own this project");
        }

        project.setAlertEmailsEnabled(input.alertsEnabled());
        project.setTrackedMethodAlertEmailsEnabled(input.trackedMethodAlertsEnabled());
        project.setAlertEmails(input.alertEmails());
        projectRepository.save(project);
    }
}

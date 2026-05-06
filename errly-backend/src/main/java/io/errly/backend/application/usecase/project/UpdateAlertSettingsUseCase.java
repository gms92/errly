package io.errly.backend.application.usecase.project;

import io.errly.backend.domain.Plan;
import io.errly.backend.domain.PlanLimits;
import io.errly.backend.domain.Project;
import io.errly.backend.domain.Subscription;
import io.errly.backend.domain.port.ProjectRepositoryPort;
import io.errly.backend.domain.port.SlackWorkspaceConnectionRepositoryPort;
import io.errly.backend.domain.port.SubscriptionRepositoryPort;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class UpdateAlertSettingsUseCase {

    private final ProjectRepositoryPort projectRepository;
    private final SubscriptionRepositoryPort subscriptionRepository;
    private final SlackWorkspaceConnectionRepositoryPort slackWorkspaceRepository;

    public UpdateAlertSettingsUseCase(ProjectRepositoryPort projectRepository,
                                      SubscriptionRepositoryPort subscriptionRepository,
                                      SlackWorkspaceConnectionRepositoryPort slackWorkspaceRepository) {
        this.projectRepository = projectRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.slackWorkspaceRepository = slackWorkspaceRepository;
    }

    public record Input(String projectId, String requestingUserId, boolean alertsEnabled,
                        List<String> alertEmails,
                        boolean slackAlertsEnabled, String slackChannelId, String slackChannelName) {}

    public void execute(Input input) {
        Project project = projectRepository.findById(input.projectId())
                .orElseThrow(() -> new IllegalArgumentException("Project not found: " + input.projectId()));

        if (!project.getUser().getId().equals(input.requestingUserId())) {
            throw new SecurityException("User does not own this project");
        }

        Subscription subscription = subscriptionRepository.findByUserId(input.requestingUserId())
                .orElseThrow(() -> new IllegalStateException("Subscription not found"));
        validateEmailSettings(input, subscription.getPlan());
        validateSlackSettings(input, subscription.getPlan());

        project.setAlertEmailsEnabled(input.alertsEnabled());
        project.setAlertEmails(input.alertEmails());
        project.setSlackAlertsEnabled(input.slackAlertsEnabled());
        project.setSlackChannelId(trimToNull(input.slackChannelId()));
        project.setSlackChannelName(trimToNull(input.slackChannelName()));
        projectRepository.save(project);
    }

    private void validateEmailSettings(Input input, Plan plan) {
        int alertEmailLimit = PlanLimits.alertEmailRecipientLimitForPlan(plan);
        if (input.alertEmails().size() > alertEmailLimit) {
            throw new IllegalStateException("Alert email recipient limit reached for current plan");
        }
    }

    private void validateSlackSettings(Input input, Plan plan) {
        boolean requestedSlackConfiguration = input.slackAlertsEnabled()
                || trimToNull(input.slackChannelId()) != null
                || trimToNull(input.slackChannelName()) != null;

        if (!requestedSlackConfiguration) {
            return;
        }

        if (plan == Plan.FREE) {
            throw new IllegalStateException("Slack alerts require a paid plan");
        }

        if (slackWorkspaceRepository.findByUserId(input.requestingUserId()).isEmpty()) {
            throw new IllegalArgumentException("Slack workspace not connected");
        }

        if (input.slackAlertsEnabled() && trimToNull(input.slackChannelId()) == null) {
            throw new IllegalArgumentException("Slack channel is required");
        }
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}

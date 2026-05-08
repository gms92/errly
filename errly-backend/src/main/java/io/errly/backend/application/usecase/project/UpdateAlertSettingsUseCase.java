package io.errly.backend.application.usecase.project;

import io.errly.backend.domain.Plan;
import io.errly.backend.domain.PlanLimits;
import io.errly.backend.domain.Project;
import io.errly.backend.domain.SlackWorkspaceConnection;
import io.errly.backend.domain.Subscription;
import io.errly.backend.domain.port.DiscordConnectionRepositoryPort;
import io.errly.backend.domain.port.ProjectRepositoryPort;
import io.errly.backend.domain.port.SlackWorkspaceConnectionRepositoryPort;
import io.errly.backend.domain.port.SubscriptionRepositoryPort;
import io.errly.backend.infrastructure.slack.SlackApiClient;
import io.errly.backend.infrastructure.slack.SlackProperties;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;

@Component
public class UpdateAlertSettingsUseCase {

    private final ProjectRepositoryPort projectRepository;
    private final SubscriptionRepositoryPort subscriptionRepository;
    private final SlackWorkspaceConnectionRepositoryPort slackWorkspaceRepository;
    private final DiscordConnectionRepositoryPort discordConnectionRepository;
    private final SlackApiClient slackApiClient;
    private final SlackProperties slackProperties;

    public UpdateAlertSettingsUseCase(ProjectRepositoryPort projectRepository,
                                      SubscriptionRepositoryPort subscriptionRepository,
                                      SlackWorkspaceConnectionRepositoryPort slackWorkspaceRepository,
                                      DiscordConnectionRepositoryPort discordConnectionRepository,
                                      SlackApiClient slackApiClient,
                                      SlackProperties slackProperties) {
        this.projectRepository = projectRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.slackWorkspaceRepository = slackWorkspaceRepository;
        this.discordConnectionRepository = discordConnectionRepository;
        this.slackApiClient = slackApiClient;
        this.slackProperties = slackProperties;
    }

    public record Input(String projectId, String requestingUserId, boolean alertsEnabled,
                        List<String> alertEmails,
                        boolean slackAlertsEnabled, String slackChannelId, String slackChannelName,
                        boolean discordAlertsEnabled, String discordGuildId, String discordGuildName,
                        String discordChannelId, String discordChannelName) {}

    public void execute(Input input) {
        Project project = projectRepository.findById(input.projectId())
                .orElseThrow(() -> new IllegalArgumentException("Project not found: " + input.projectId()));

        if (!project.getUser().getId().equals(input.requestingUserId())) {
            throw new SecurityException("User does not own this project");
        }

        Subscription subscription = subscriptionRepository.findByUserId(input.requestingUserId())
                .orElseThrow(() -> new IllegalStateException("Subscription not found"));
        validateEmailSettings(input, subscription.getPlan());
        ResolvedSlackChannel resolvedSlackChannel = resolveSlackChannel(input, subscription.getPlan());
        validateDiscordSettings(input, subscription.getPlan());

        project.setAlertEmailsEnabled(input.alertsEnabled());
        project.setAlertEmails(input.alertEmails());
        project.setSlackAlertsEnabled(input.slackAlertsEnabled());
        project.setSlackChannelId(resolvedSlackChannel != null ? resolvedSlackChannel.id() : null);
        project.setSlackChannelName(resolvedSlackChannel != null ? resolvedSlackChannel.name() : null);
        project.setDiscordAlertsEnabled(input.discordAlertsEnabled());
        project.setDiscordGuildId(trimToNull(input.discordGuildId()));
        project.setDiscordGuildName(trimToNull(input.discordGuildName()));
        project.setDiscordChannelId(trimToNull(input.discordChannelId()));
        project.setDiscordChannelName(trimToNull(input.discordChannelName()));
        projectRepository.save(project);
    }

    private void validateEmailSettings(Input input, Plan plan) {
        int alertEmailLimit = PlanLimits.alertEmailRecipientLimitForPlan(plan);
        if (input.alertEmails().size() > alertEmailLimit) {
            throw new IllegalStateException("Alert email recipient limit reached for current plan");
        }
    }

    private ResolvedSlackChannel resolveSlackChannel(Input input, Plan plan) {
        boolean requestedSlackConfiguration = input.slackAlertsEnabled()
                || trimToNull(input.slackChannelId()) != null
                || trimToNull(input.slackChannelName()) != null;

        if (!requestedSlackConfiguration) {
            return null;
        }

        if (plan == Plan.FREE) {
            throw new IllegalStateException("Slack alerts require a paid plan");
        }

        String requestedChannelId = trimToNull(input.slackChannelId());
        String requestedChannelName = trimToNull(input.slackChannelName());
        if (input.slackAlertsEnabled() && requestedChannelId == null && requestedChannelName == null) {
            throw new IllegalArgumentException("Slack channel is required");
        }

        List<SlackApiClient.Channel> channels = listAvailableSlackChannels(input.requestingUserId());
        if (channels.isEmpty()) {
            throw new IllegalArgumentException("Slack workspace not connected");
        }

        return channels.stream()
                .filter(channel -> matchesSlackChannel(channel, requestedChannelId, requestedChannelName))
                .findFirst()
                .map(channel -> new ResolvedSlackChannel(channel.id(), channel.name()))
                .orElseThrow(() -> new IllegalArgumentException("Slack channel not found: " + requestedSlackChannelValue(requestedChannelId, requestedChannelName)));
    }

    private List<SlackApiClient.Channel> listAvailableSlackChannels(String userId) {
        SlackWorkspaceConnection connection = slackWorkspaceRepository.findByUserId(userId).orElse(null);
        if (connection != null) {
            return slackApiClient.listChannels(connection.getBotAccessToken());
        }
        if (slackProperties.localDevWorkspaceEnabled()) {
            return List.of(
                    new SlackApiClient.Channel("CLOCALDEV1", "local-alerts"),
                    new SlackApiClient.Channel("CLOCALDEV2", "dev-incidents")
            );
        }
        return List.of();
    }

    private boolean matchesSlackChannel(SlackApiClient.Channel channel, String requestedChannelId, String requestedChannelName) {
        if (requestedChannelId != null && requestedChannelId.equals(channel.id())) {
            return true;
        }
        return requestedChannelName != null
                && normalizeSlackChannelName(requestedChannelName).equals(normalizeSlackChannelName(channel.name()));
    }

    private void validateDiscordSettings(Input input, Plan plan) {
        boolean requestedDiscordConfiguration = input.discordAlertsEnabled()
                || trimToNull(input.discordGuildId()) != null
                || trimToNull(input.discordGuildName()) != null
                || trimToNull(input.discordChannelId()) != null
                || trimToNull(input.discordChannelName()) != null;

        if (!requestedDiscordConfiguration) {
            return;
        }

        if (plan == Plan.FREE) {
            throw new IllegalStateException("Discord alerts require a paid plan");
        }

        if (discordConnectionRepository.findByUserId(input.requestingUserId()).isEmpty()) {
            throw new IllegalArgumentException("Discord connection not found");
        }

        if (input.discordAlertsEnabled() && trimToNull(input.discordGuildId()) == null) {
            throw new IllegalArgumentException("Discord guild is required");
        }

        if (input.discordAlertsEnabled() && trimToNull(input.discordChannelId()) == null) {
            throw new IllegalArgumentException("Discord channel is required");
        }
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String normalizeSlackChannelName(String value) {
        String trimmed = trimToNull(value);
        if (trimmed == null) {
            return null;
        }
        String withoutHash = trimmed.startsWith("#") ? trimmed.substring(1) : trimmed;
        return withoutHash.toLowerCase(Locale.ROOT);
    }

    private String requestedSlackChannelValue(String requestedChannelId, String requestedChannelName) {
        return requestedChannelName != null ? requestedChannelName : requestedChannelId;
    }

    private record ResolvedSlackChannel(String id, String name) {}
}

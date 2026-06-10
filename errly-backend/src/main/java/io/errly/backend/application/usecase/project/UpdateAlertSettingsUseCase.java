package io.errly.backend.application.usecase.project;

import io.errly.backend.domain.Plan;
import io.errly.backend.domain.PlanLimits;
import io.errly.backend.domain.Project;
import io.errly.backend.domain.DiscordConnection;
import io.errly.backend.domain.SlackWorkspaceConnection;
import io.errly.backend.domain.Subscription;
import io.errly.backend.domain.TelegramConnection;
import io.errly.backend.domain.port.DiscordConnectionRepositoryPort;
import io.errly.backend.domain.port.ProjectRepositoryPort;
import io.errly.backend.domain.port.SlackWorkspaceConnectionRepositoryPort;
import io.errly.backend.domain.port.SubscriptionRepositoryPort;
import io.errly.backend.domain.port.TelegramConnectionRepositoryPort;
import io.errly.backend.infrastructure.discord.DiscordApiClient;
import io.errly.backend.infrastructure.slack.SlackApiClient;
import io.errly.backend.infrastructure.slack.SlackProperties;
import io.errly.backend.infrastructure.telegram.TelegramApiClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;

@Component
public class UpdateAlertSettingsUseCase {

    private static final Logger log = LoggerFactory.getLogger(UpdateAlertSettingsUseCase.class);

    private final ProjectRepositoryPort projectRepository;
    private final SubscriptionRepositoryPort subscriptionRepository;
    private final SlackWorkspaceConnectionRepositoryPort slackWorkspaceRepository;
    private final DiscordConnectionRepositoryPort discordConnectionRepository;
    private final TelegramConnectionRepositoryPort telegramConnectionRepository;
    private final SlackApiClient slackApiClient;
    private final DiscordApiClient discordApiClient;
    private final TelegramApiClient telegramApiClient;
    private final SlackProperties slackProperties;

    public UpdateAlertSettingsUseCase(ProjectRepositoryPort projectRepository,
                                      SubscriptionRepositoryPort subscriptionRepository,
                                      SlackWorkspaceConnectionRepositoryPort slackWorkspaceRepository,
                                      DiscordConnectionRepositoryPort discordConnectionRepository,
                                      TelegramConnectionRepositoryPort telegramConnectionRepository,
                                      SlackApiClient slackApiClient,
                                      DiscordApiClient discordApiClient,
                                      TelegramApiClient telegramApiClient,
                                      SlackProperties slackProperties) {
        this.projectRepository = projectRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.slackWorkspaceRepository = slackWorkspaceRepository;
        this.discordConnectionRepository = discordConnectionRepository;
        this.telegramConnectionRepository = telegramConnectionRepository;
        this.slackApiClient = slackApiClient;
        this.discordApiClient = discordApiClient;
        this.telegramApiClient = telegramApiClient;
        this.slackProperties = slackProperties;
    }

    public record Input(String projectId, String requestingUserId, Boolean alertsEnabled,
                        List<String> alertEmails,
                        Boolean slackAlertsEnabled, String slackChannelId, String slackChannelName,
                        Boolean discordAlertsEnabled, String discordGuildId, String discordGuildName,
                        String discordChannelId, String discordChannelName,
                        Boolean telegramAlertsEnabled, String telegramChatId, String telegramChatTitle,
                        String telegramChatType) {

        public Input(String projectId, String requestingUserId, Boolean alertsEnabled,
                     List<String> alertEmails,
                     Boolean slackAlertsEnabled, String slackChannelId, String slackChannelName,
                     Boolean discordAlertsEnabled, String discordGuildId, String discordGuildName,
                     String discordChannelId, String discordChannelName) {
            this(projectId, requestingUserId, alertsEnabled, alertEmails,
                    slackAlertsEnabled, slackChannelId, slackChannelName,
                    discordAlertsEnabled, discordGuildId, discordGuildName,
                    discordChannelId, discordChannelName,
                    null, null, null, null);
        }
    }

    public void execute(Input input) {
        log.info("event=alert_settings.update.started projectId={} userId={} emailAlertsEnabled={} emailRecipientCount={} slackEnabled={} discordEnabled={} telegramEnabled={}",
                input.projectId(), input.requestingUserId(), input.alertsEnabled(), input.alertEmails() != null ? input.alertEmails().size() : null,
                input.slackAlertsEnabled(), input.discordAlertsEnabled(), input.telegramAlertsEnabled());
        Project project = projectRepository.findById(input.projectId())
                .orElseThrow(() -> new IllegalArgumentException("Project not found: " + input.projectId()));

        if (!project.getUser().getId().equals(input.requestingUserId())) {
            log.warn("event=alert_settings.update.rejected projectId={} userId={} reason=project_ownership_mismatch",
                    input.projectId(), input.requestingUserId());
            throw new SecurityException("User does not own this project");
        }
        log.info("event=alert_settings.project.confirmed projectId={} ownerUserId={}", project.getId(), project.getUser().getId());

        Subscription subscription = subscriptionRepository.findByUserId(input.requestingUserId())
                .orElseThrow(() -> new IllegalStateException("Subscription not found"));
        boolean emailSettingsRequested = emailSettingsRequested(input);
        boolean slackSettingsRequested = slackSettingsRequested(input);
        boolean discordSettingsRequested = discordSettingsRequested(input);
        boolean telegramSettingsRequested = telegramSettingsRequested(input);

        validateEmailSettings(input, subscription.getPlan(), emailSettingsRequested);
        ResolvedSlackChannel resolvedSlackChannel = resolveSlackChannel(input, subscription.getPlan());
        ResolvedDiscordChannel resolvedDiscordChannel = resolveDiscordChannel(input, subscription.getPlan());
        ResolvedTelegramDestination resolvedTelegramDestination = resolveTelegramDestination(input, subscription.getPlan());

        if (emailSettingsRequested) {
            project.setAlertEmailsEnabled(Boolean.TRUE.equals(input.alertsEnabled()));
            project.setAlertEmails(input.alertEmails() != null ? input.alertEmails() : List.of());
        }
        if (slackSettingsRequested) {
            project.setSlackAlertsEnabled(Boolean.TRUE.equals(input.slackAlertsEnabled()));
            project.setSlackChannelId(resolvedSlackChannel != null ? resolvedSlackChannel.id() : null);
            project.setSlackChannelName(resolvedSlackChannel != null ? resolvedSlackChannel.name() : null);
        }
        if (discordSettingsRequested) {
            project.setDiscordAlertsEnabled(Boolean.TRUE.equals(input.discordAlertsEnabled()));
            project.setDiscordGuildId(resolvedDiscordChannel != null ? resolvedDiscordChannel.guildId() : null);
            project.setDiscordGuildName(resolvedDiscordChannel != null ? resolvedDiscordChannel.guildName() : null);
            project.setDiscordChannelId(resolvedDiscordChannel != null ? resolvedDiscordChannel.channelId() : null);
            project.setDiscordChannelName(resolvedDiscordChannel != null ? resolvedDiscordChannel.channelName() : null);
        }
        if (telegramSettingsRequested) {
            project.setTelegramAlertsEnabled(Boolean.TRUE.equals(input.telegramAlertsEnabled()));
            project.setTelegramChatId(resolvedTelegramDestination != null ? resolvedTelegramDestination.chatId() : null);
            project.setTelegramChatTitle(resolvedTelegramDestination != null ? resolvedTelegramDestination.chatTitle() : null);
            project.setTelegramChatType(resolvedTelegramDestination != null ? resolvedTelegramDestination.chatType() : null);
        }
        projectRepository.save(project);
        log.info("event=alert_settings.update.completed projectId={} userId={} emailsEnabled={} emailRecipientCount={} slackChannelId={} slackChannelName={} discordGuildId={} discordGuildName={} discordChannelId={} discordChannelName={} telegramChatId={} telegramChatTitle={} telegramChatType={}",
                project.getId(), input.requestingUserId(), project.isAlertEmailsEnabled(), project.getAlertEmails().size(),
                project.getSlackChannelId(), project.getSlackChannelName(),
                project.getDiscordGuildId(), project.getDiscordGuildName(),
                project.getDiscordChannelId(), project.getDiscordChannelName(),
                project.getTelegramChatId(), project.getTelegramChatTitle(), project.getTelegramChatType());
    }

    private void validateEmailSettings(Input input, Plan plan, boolean emailSettingsRequested) {
        if (!emailSettingsRequested) {
            return;
        }
        int alertEmailLimit = PlanLimits.alertEmailRecipientLimitForPlan(plan);
        int requestedAlertEmailCount = input.alertEmails() != null ? input.alertEmails().size() : 0;
        if (requestedAlertEmailCount > alertEmailLimit) {
            throw new IllegalStateException("Alert email recipient limit reached for current plan");
        }
    }

    private ResolvedSlackChannel resolveSlackChannel(Input input, Plan plan) {
        boolean requestedSlackConfiguration = slackSettingsRequested(input);

        if (!requestedSlackConfiguration) {
            log.info("event=alert_settings.provider.skipped projectId={} userId={} provider=slack reason=no_settings_requested",
                    input.projectId(), input.requestingUserId());
            return null;
        }

        if (plan == Plan.FREE) {
            log.warn("event=alert_settings.update.rejected projectId={} userId={} provider=slack reason=free_plan",
                    input.projectId(), input.requestingUserId());
            throw new IllegalStateException("Slack alerts require a paid plan");
        }

        String requestedChannelId = trimToNull(input.slackChannelId());
        String requestedChannelName = trimToNull(input.slackChannelName());
        if (Boolean.TRUE.equals(input.slackAlertsEnabled()) && requestedChannelId == null && requestedChannelName == null) {
            log.info("event=alert_settings.provider.pending projectId={} userId={} provider=slack reason=channel_not_selected",
                    input.projectId(), input.requestingUserId());
            return null;
        }

        if (!Boolean.TRUE.equals(input.slackAlertsEnabled())) {
            return null;
        }

        List<SlackApiClient.Channel> channels = listAvailableSlackChannels(input.requestingUserId());
        if (channels.isEmpty()) {
            log.warn("event=alert_settings.update.rejected projectId={} userId={} provider=slack reason=no_workspace_connection",
                    input.projectId(), input.requestingUserId());
            throw new IllegalArgumentException("Slack workspace not connected");
        }

        ResolvedSlackChannel resolvedChannel = channels.stream()
                .filter(channel -> matchesSlackChannel(channel, requestedChannelId, requestedChannelName))
                .findFirst()
                .map(channel -> new ResolvedSlackChannel(channel.id(), channel.name()))
                .orElseThrow(() -> new IllegalArgumentException("Slack channel not found: " + requestedSlackChannelValue(requestedChannelId, requestedChannelName)));
        log.info("event=alert_settings.channel.resolved projectId={} userId={} provider=slack requestedChannelId={} requestedChannelName={} resolvedChannelId={} resolvedChannelName={}",
                input.projectId(), input.requestingUserId(), requestedChannelId, requestedChannelName, resolvedChannel.id(), resolvedChannel.name());
        return resolvedChannel;
    }

    private List<SlackApiClient.Channel> listAvailableSlackChannels(String userId) {
        SlackWorkspaceConnection connection = slackWorkspaceRepository.findByUserId(userId).orElse(null);
        if (connection != null) {
            log.info("Listing Slack channels for alert settings userId={} teamId={} teamName={}",
                    userId, connection.getSlackTeamId(), connection.getSlackTeamName());
            return slackApiClient.listChannels(connection.getBotAccessToken());
        }
        if (slackProperties.localDevWorkspaceEnabled()) {
            log.info("Using local Slack dev workspace fallback userId={} teamId={} teamName={}",
                    userId, slackProperties.localDevWorkspaceTeamId(), slackProperties.localDevWorkspaceTeamName());
            return List.of(
                    new SlackApiClient.Channel("CLOCALDEV1", "local-alerts"),
                    new SlackApiClient.Channel("CLOCALDEV2", "dev-incidents")
            );
        }
        log.info("No Slack channels available for alert settings userId={}", userId);
        return List.of();
    }

    private boolean matchesSlackChannel(SlackApiClient.Channel channel, String requestedChannelId, String requestedChannelName) {
        if (requestedChannelId != null && requestedChannelId.equals(channel.id())) {
            return true;
        }
        return requestedChannelName != null
                && normalizeSlackChannelName(requestedChannelName).equals(normalizeSlackChannelName(channel.name()));
    }

    private ResolvedDiscordChannel resolveDiscordChannel(Input input, Plan plan) {
        boolean requestedDiscordConfiguration = discordSettingsRequested(input);

        if (!requestedDiscordConfiguration) {
            log.info("event=alert_settings.provider.skipped projectId={} userId={} provider=discord reason=no_settings_requested",
                    input.projectId(), input.requestingUserId());
            return null;
        }

        if (plan == Plan.FREE) {
            log.warn("event=alert_settings.update.rejected projectId={} userId={} provider=discord reason=free_plan",
                    input.projectId(), input.requestingUserId());
            throw new IllegalStateException("Discord alerts require a paid plan");
        }

        String requestedGuildId = trimToNull(input.discordGuildId());
        String requestedGuildName = trimToNull(input.discordGuildName());
        String requestedChannelId = trimToNull(input.discordChannelId());
        String requestedChannelName = trimToNull(input.discordChannelName());
        if (Boolean.TRUE.equals(input.discordAlertsEnabled())
                && requestedGuildId == null
                && requestedGuildName == null
                && requestedChannelId == null
                && requestedChannelName == null) {
            log.info("event=alert_settings.provider.pending projectId={} userId={} provider=discord reason=guild_or_channel_not_selected",
                    input.projectId(), input.requestingUserId());
            return null;
        }

        log.info("event=alert_settings.channel.resolution_started projectId={} userId={} provider=discord requestedGuildId={} requestedGuildName={} requestedChannelId={} requestedChannelName={}",
                input.projectId(), input.requestingUserId(), requestedGuildId, requestedGuildName, requestedChannelId, requestedChannelName);

        if (!Boolean.TRUE.equals(input.discordAlertsEnabled())) {
            return null;
        }

        if (requestedGuildId == null && requestedGuildName == null) {
            log.warn("event=alert_settings.update.rejected projectId={} userId={} provider=discord reason=missing_guild_selection",
                    input.projectId(), input.requestingUserId());
            throw new IllegalArgumentException("Discord guild is required");
        }

        if (requestedChannelId == null && requestedChannelName == null) {
            log.warn("event=alert_settings.update.rejected projectId={} userId={} provider=discord reason=missing_channel_selection",
                    input.projectId(), input.requestingUserId());
            throw new IllegalArgumentException("Discord channel is required");
        }

        DiscordConnection connection = discordConnectionRepository.findByUserId(input.requestingUserId())
                .orElseThrow(() -> new IllegalArgumentException("Discord connection not found"));

        List<DiscordApiClient.Guild> guilds = discordApiClient.listGuilds(connection.getAccessToken());
        log.info("event=alert_settings.candidates.loaded projectId={} userId={} provider=discord type=guilds discordUserId={} candidateCount={}",
                input.projectId(), input.requestingUserId(), connection.getDiscordUserId(), guilds.size());
        DiscordApiClient.Guild resolvedGuild = guilds.stream()
                .filter(guild -> matchesDiscordGuild(guild, requestedGuildId, requestedGuildName))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Discord guild not found: " + requestedDiscordValue(requestedGuildId, requestedGuildName)));

        List<DiscordApiClient.Channel> channels = discordApiClient.listGuildChannels(connection.getAccessToken(), resolvedGuild.id()).stream()
                .filter(channel -> channel.type() == 0)
                .toList();
        log.info("event=alert_settings.candidates.loaded projectId={} userId={} provider=discord type=channels discordUserId={} guildId={} guildName={} candidateCount={}",
                input.projectId(), input.requestingUserId(), connection.getDiscordUserId(), resolvedGuild.id(), resolvedGuild.name(), channels.size());
        DiscordApiClient.Channel resolvedChannel = channels.stream()
                .filter(channel -> matchesDiscordChannel(channel, requestedChannelId, requestedChannelName))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Discord channel not found: " + requestedDiscordValue(requestedChannelId, requestedChannelName)));

        ResolvedDiscordChannel resolved = new ResolvedDiscordChannel(resolvedGuild.id(), resolvedGuild.name(), resolvedChannel.id(), resolvedChannel.name());
        log.info("event=alert_settings.channel.resolved projectId={} userId={} provider=discord discordUserId={} guildId={} guildName={} channelId={} channelName={}",
                input.projectId(), input.requestingUserId(), connection.getDiscordUserId(),
                resolved.guildId(), resolved.guildName(), resolved.channelId(), resolved.channelName());
        return resolved;
    }

    private boolean matchesDiscordGuild(DiscordApiClient.Guild guild, String requestedGuildId, String requestedGuildName) {
        if (requestedGuildId != null && requestedGuildId.equals(guild.id())) {
            return true;
        }
        return requestedGuildName != null && requestedGuildName.equals(guild.name());
    }

    private boolean matchesDiscordChannel(DiscordApiClient.Channel channel, String requestedChannelId, String requestedChannelName) {
        if (requestedChannelId != null && requestedChannelId.equals(channel.id())) {
            return true;
        }
        return requestedChannelName != null && requestedChannelName.equals(channel.name());
    }

    private ResolvedTelegramDestination resolveTelegramDestination(Input input, Plan plan) {
        boolean requestedTelegramConfiguration = telegramSettingsRequested(input);

        if (!requestedTelegramConfiguration) {
            log.info("event=alert_settings.provider.skipped projectId={} userId={} provider=telegram reason=no_settings_requested",
                    input.projectId(), input.requestingUserId());
            return null;
        }

        String requestedChatId = trimToNull(input.telegramChatId());
        String requestedChatTitle = trimToNull(input.telegramChatTitle());
        String requestedChatType = trimToNull(input.telegramChatType());
        if (Boolean.TRUE.equals(input.telegramAlertsEnabled())
                && requestedChatId == null
                && requestedChatTitle == null
                && requestedChatType == null) {
            log.info("event=alert_settings.provider.pending projectId={} userId={} provider=telegram reason=destination_not_selected",
                    input.projectId(), input.requestingUserId());
            return null;
        }

        if (!Boolean.TRUE.equals(input.telegramAlertsEnabled())) {
            return null;
        }

        TelegramConnection connection = telegramConnectionRepository.findByUserId(input.requestingUserId())
                .orElseThrow(() -> new IllegalArgumentException("Telegram connection not found"));

        List<TelegramApiClient.Destination> destinations = telegramApiClient.listDestinations(connection.getTelegramUserId());
        log.info("event=alert_settings.candidates.loaded projectId={} userId={} provider=telegram type=destinations telegramUserId={} candidateCount={}",
                input.projectId(), input.requestingUserId(), connection.getTelegramUserId(), destinations.size());
        TelegramApiClient.Destination resolvedDestination = destinations.stream()
                .filter(destination -> matchesTelegramDestination(destination, requestedChatId, requestedChatTitle, requestedChatType))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Telegram destination not found: " + requestedTelegramValue(requestedChatId, requestedChatTitle)));

        if (plan == Plan.FREE && !isDirectMessageType(resolvedDestination.type())) {
            log.warn("event=alert_settings.update.rejected projectId={} userId={} provider=telegram reason=free_plan_non_dm_destination chatType={}",
                    input.projectId(), input.requestingUserId(), resolvedDestination.type());
            throw new IllegalStateException("Free plan Telegram alerts can only target direct messages. Upgrade to Pro for groups and channels.");
        }

        log.info("event=alert_settings.channel.resolved projectId={} userId={} provider=telegram telegramUserId={} chatId={} chatTitle={} chatType={}",
                input.projectId(), input.requestingUserId(), connection.getTelegramUserId(),
                resolvedDestination.id(), resolvedDestination.title(), resolvedDestination.type());
        return new ResolvedTelegramDestination(
                resolvedDestination.id(),
                resolvedDestination.title(),
                resolvedDestination.type()
        );
    }

    private boolean matchesTelegramDestination(TelegramApiClient.Destination destination,
                                               String requestedChatId,
                                               String requestedChatTitle,
                                               String requestedChatType) {
        if (requestedChatId != null && requestedChatId.equals(destination.id())) {
            return requestedChatType == null || requestedChatType.equalsIgnoreCase(destination.type());
        }
        if (requestedChatTitle != null && requestedChatTitle.equals(destination.title())) {
            return requestedChatType == null || requestedChatType.equalsIgnoreCase(destination.type());
        }
        return false;
    }

    private boolean isDirectMessageType(String chatType) {
        String normalizedType = trimToNull(chatType);
        if (normalizedType == null) {
            return false;
        }
        return switch (normalizedType.toLowerCase(Locale.ROOT)) {
            case "private", "dm", "direct", "direct_message" -> true;
            default -> false;
        };
    }

    private String requestedTelegramValue(String requestedChatId, String requestedChatTitle) {
        return requestedChatTitle != null ? requestedChatTitle : requestedChatId;
    }

    private String requestedDiscordValue(String requestedId, String requestedName) {
        return requestedName != null ? requestedName : requestedId;
    }

    private boolean emailSettingsRequested(Input input) {
        return input.alertsEnabled() != null || input.alertEmails() != null;
    }

    private boolean slackSettingsRequested(Input input) {
        return input.slackAlertsEnabled() != null
                || trimToNull(input.slackChannelId()) != null
                || trimToNull(input.slackChannelName()) != null;
    }

    private boolean discordSettingsRequested(Input input) {
        return input.discordAlertsEnabled() != null
                || trimToNull(input.discordGuildId()) != null
                || trimToNull(input.discordGuildName()) != null
                || trimToNull(input.discordChannelId()) != null
                || trimToNull(input.discordChannelName()) != null;
    }

    private boolean telegramSettingsRequested(Input input) {
        return input.telegramAlertsEnabled() != null
                || trimToNull(input.telegramChatId()) != null
                || trimToNull(input.telegramChatTitle()) != null
                || trimToNull(input.telegramChatType()) != null;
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
    private record ResolvedDiscordChannel(String guildId, String guildName, String channelId, String channelName) {}
    private record ResolvedTelegramDestination(String chatId, String chatTitle, String chatType) {}
}

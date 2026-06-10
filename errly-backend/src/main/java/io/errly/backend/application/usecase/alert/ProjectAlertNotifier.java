package io.errly.backend.application.usecase.alert;

import io.errly.backend.domain.DiscordConnection;
import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.Plan;
import io.errly.backend.domain.PlanLimits;
import io.errly.backend.domain.Project;
import io.errly.backend.domain.SlackWorkspaceConnection;
import io.errly.backend.domain.Subscription;
import io.errly.backend.domain.TelegramConnection;
import io.errly.backend.domain.port.DiscordConnectionRepositoryPort;
import io.errly.backend.domain.port.DiscordNotificationPort;
import io.errly.backend.domain.port.EmailNotificationPort;
import io.errly.backend.domain.port.SlackNotificationPort;
import io.errly.backend.domain.port.SlackWorkspaceConnectionRepositoryPort;
import io.errly.backend.domain.port.SubscriptionRepositoryPort;
import io.errly.backend.domain.port.TelegramConnectionRepositoryPort;
import io.errly.backend.domain.port.TelegramNotificationPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class ProjectAlertNotifier {

    private static final Logger log = LoggerFactory.getLogger(ProjectAlertNotifier.class);

    private final EmailNotificationPort emailPort;
    private final SlackNotificationPort slackPort;
    private final DiscordNotificationPort discordPort;
    private final TelegramNotificationPort telegramPort;
    private final SubscriptionRepositoryPort subscriptionRepo;
    private final SlackWorkspaceConnectionRepositoryPort slackRepo;
    private final DiscordConnectionRepositoryPort discordRepo;
    private final TelegramConnectionRepositoryPort telegramRepo;

    public ProjectAlertNotifier(EmailNotificationPort emailPort,
                                SlackNotificationPort slackPort,
                                DiscordNotificationPort discordPort,
                                TelegramNotificationPort telegramPort,
                                SubscriptionRepositoryPort subscriptionRepo,
                                SlackWorkspaceConnectionRepositoryPort slackRepo,
                                DiscordConnectionRepositoryPort discordRepo,
                                TelegramConnectionRepositoryPort telegramRepo) {
        this.emailPort = emailPort;
        this.slackPort = slackPort;
        this.discordPort = discordPort;
        this.telegramPort = telegramPort;
        this.subscriptionRepo = subscriptionRepo;
        this.slackRepo = slackRepo;
        this.discordRepo = discordRepo;
        this.telegramRepo = telegramRepo;
    }

    public void notifyNewError(Project project, ErrorDocument error) {
        log.info("event=alert.dispatch.started projectId={} userId={} provider=all alertType=new_error errorId={}",
                project.getId(), project.getUser() != null ? project.getUser().getId() : null, error.getId());
        Subscription subscription = loadSubscription(project);
        if (canSendErrorEmail(project, subscription)) {
            emailPort.sendNewErrorAlert(project, error);
        }
        withSlackConnection(project, subscription, connection -> slackPort.sendNewErrorAlert(project, error, connection));
        withDiscordConnection(project, subscription, connection -> discordPort.sendNewErrorAlert(project, error, connection));
        withTelegramConnection(project, subscription, connection -> telegramPort.sendNewErrorAlert(project, error, connection));
    }

    public void notifySpike(Project project, ErrorDocument error) {
        log.info("event=alert.dispatch.started projectId={} userId={} provider=all alertType=spike errorId={}",
                project.getId(), project.getUser() != null ? project.getUser().getId() : null, error.getId());
        Subscription subscription = loadSubscription(project);
        if (canSendErrorEmail(project, subscription)) {
            emailPort.sendSpikeAlert(project, error);
        }
        withSlackConnection(project, subscription, connection -> slackPort.sendSpikeAlert(project, error, connection));
        withDiscordConnection(project, subscription, connection -> discordPort.sendSpikeAlert(project, error, connection));
        withTelegramConnection(project, subscription, connection -> telegramPort.sendSpikeAlert(project, error, connection));
    }

    public void notifyResolvedReturned(Project project, ErrorDocument error) {
        log.info("event=alert.dispatch.started projectId={} userId={} provider=all alertType=resolved_returned errorId={}",
                project.getId(), project.getUser() != null ? project.getUser().getId() : null, error.getId());
        Subscription subscription = loadSubscription(project);
        if (canSendErrorEmail(project, subscription)) {
            emailPort.sendResolvedReturnedAlert(project, error);
        }
        withSlackConnection(project, subscription, connection -> slackPort.sendResolvedReturnedAlert(project, error, connection));
        withDiscordConnection(project, subscription, connection -> discordPort.sendResolvedReturnedAlert(project, error, connection));
        withTelegramConnection(project, subscription, connection -> telegramPort.sendResolvedReturnedAlert(project, error, connection));
    }

    private boolean canSendErrorEmail(Project project, Subscription subscription) {
        if (!project.isAlertEmailsEnabled() || project.getAlertEmails().isEmpty() || subscription == null) {
            log.info("event=alert.dispatch.skipped projectId={} userId={} provider=email reason={} emailEnabled={} emailCount={} subscriptionPresent={}",
                    project.getId(),
                    project.getUser() != null ? project.getUser().getId() : null,
                    subscription == null ? "missing_subscription_or_user" : "email_disabled_or_no_recipients",
                    project.isAlertEmailsEnabled(), project.getAlertEmails().size(), subscription != null);
            return false;
        }

        long limit = PlanLimits.emailAlertLimitPerPeriodForPlan(subscription.getPlan());
        if (subscription.getEmailAlertCountCurrentPeriod() >= limit) {
            log.info("event=alert.dispatch.skipped projectId={} userId={} provider=email reason=quota_reached plan={} count={} limit={}",
                    project.getId(),
                    subscription.getUserId(), subscription.getPlan(),
                    subscription.getEmailAlertCountCurrentPeriod(), limit);
            return false;
        }

        subscription.setEmailAlertCountCurrentPeriod(subscription.getEmailAlertCountCurrentPeriod() + 1);
        subscriptionRepo.save(subscription);
        log.info("event=alert.dispatch.sent projectId={} userId={} provider=email plan={} newCount={} recipientCount={}",
                project.getId(), subscription.getUserId(), subscription.getPlan(),
                subscription.getEmailAlertCountCurrentPeriod(), project.getAlertEmails().size());
        return true;
    }

    private void withSlackConnection(Project project, Subscription subscription, SlackSendOperation operation) {
        if (!project.isSlackAlertsEnabled() || isBlank(project.getSlackChannelId()) || project.getUser() == null) {
            log.info("event=alert.dispatch.skipped projectId={} userId={} provider=slack reason=missing_slack_configuration_or_user slackEnabled={} channelIdPresent={} userPresent={}",
                    project.getId(), project.getUser() != null ? project.getUser().getId() : null, project.isSlackAlertsEnabled(),
                    !isBlank(project.getSlackChannelId()), project.getUser() != null);
            return;
        }

        if (subscription == null || subscription.getPlan() == Plan.FREE) {
            log.info("event=alert.dispatch.skipped projectId={} userId={} provider=slack reason=missing_paid_subscription subscriptionPresent={} plan={}",
                    project.getId(), project.getUser().getId(), subscription != null, subscription != null ? subscription.getPlan() : null);
            return;
        }

        SlackWorkspaceConnection connection = slackRepo.findByUserId(project.getUser().getId()).orElse(null);
        if (connection == null) {
            log.info("event=alert.dispatch.skipped projectId={} userId={} provider=slack reason=workspace_connection_missing channelId={}",
                    project.getId(), project.getUser().getId(), project.getSlackChannelId());
            return;
        }

        try {
            log.info("event=alert.dispatch.started projectId={} userId={} provider=slack teamId={} teamName={} channelId={}",
                    project.getId(), project.getUser().getId(), connection.getSlackTeamId(),
                    connection.getSlackTeamName(), project.getSlackChannelId());
            operation.send(connection);
            log.info("event=alert.dispatch.sent projectId={} userId={} provider=slack teamId={} channelId={}",
                    project.getId(), project.getUser().getId(), connection.getSlackTeamId(), project.getSlackChannelId());
        } catch (RuntimeException ex) {
            log.warn("event=alert.dispatch.failed projectId={} userId={} provider=slack channelId={}",
                    project.getId(), project.getUser().getId(), project.getSlackChannelId(), ex);
        }
    }

    private void withDiscordConnection(Project project, Subscription subscription, DiscordSendOperation operation) {
        if (!project.isDiscordAlertsEnabled() || isBlank(project.getDiscordChannelId()) || project.getUser() == null) {
            log.info("event=alert.dispatch.skipped projectId={} userId={} provider=discord reason=missing_discord_configuration_or_user discordEnabled={} channelIdPresent={} userPresent={}",
                    project.getId(), project.getUser() != null ? project.getUser().getId() : null, project.isDiscordAlertsEnabled(),
                    !isBlank(project.getDiscordChannelId()), project.getUser() != null);
            return;
        }

        if (subscription == null || subscription.getPlan() == Plan.FREE) {
            log.info("event=alert.dispatch.skipped projectId={} userId={} provider=discord reason=missing_paid_subscription subscriptionPresent={} plan={}",
                    project.getId(), project.getUser().getId(), subscription != null, subscription != null ? subscription.getPlan() : null);
            return;
        }

        DiscordConnection connection = discordRepo.findByUserId(project.getUser().getId()).orElse(null);
        if (connection == null) {
            log.info("event=alert.dispatch.skipped projectId={} userId={} provider=discord reason=discord_connection_missing guildId={} channelId={}",
                    project.getId(), project.getUser().getId(), project.getDiscordGuildId(), project.getDiscordChannelId());
            return;
        }

        try {
            log.info("event=alert.dispatch.started projectId={} userId={} provider=discord discordUserId={} guildId={} guildName={} channelId={} channelName={}",
                    project.getId(), project.getUser().getId(), connection.getDiscordUserId(),
                    project.getDiscordGuildId(), project.getDiscordGuildName(),
                    project.getDiscordChannelId(), project.getDiscordChannelName());
            operation.send(connection);
            log.info("event=alert.dispatch.sent projectId={} userId={} provider=discord discordUserId={} channelId={}",
                    project.getId(), project.getUser().getId(), connection.getDiscordUserId(), project.getDiscordChannelId());
        } catch (RuntimeException ex) {
            log.warn("event=alert.dispatch.failed projectId={} userId={} provider=discord channelId={}",
                    project.getId(), project.getUser().getId(), project.getDiscordChannelId(), ex);
        }
    }

    private void withTelegramConnection(Project project, Subscription subscription, TelegramSendOperation operation) {
        if (!project.isTelegramAlertsEnabled() || isBlank(project.getTelegramChatId()) || project.getUser() == null) {
            log.info("event=alert.dispatch.skipped projectId={} userId={} provider=telegram reason=missing_telegram_configuration_or_user telegramEnabled={} chatIdPresent={} userPresent={}",
                    project.getId(), project.getUser() != null ? project.getUser().getId() : null, project.isTelegramAlertsEnabled(),
                    !isBlank(project.getTelegramChatId()), project.getUser() != null);
            return;
        }

        if (subscription == null) {
            log.info("event=alert.dispatch.skipped projectId={} userId={} provider=telegram reason=missing_subscription",
                    project.getId(), project.getUser().getId());
            return;
        }

        if (subscription.getPlan() == Plan.FREE && !isTelegramDirectMessage(project.getTelegramChatType())) {
            log.info("event=alert.dispatch.skipped projectId={} userId={} provider=telegram reason=free_plan_non_dm_destination chatType={}",
                    project.getId(), project.getUser().getId(), project.getTelegramChatType());
            return;
        }

        TelegramConnection connection = telegramRepo.findByUserId(project.getUser().getId()).orElse(null);
        if (connection == null) {
            log.info("event=alert.dispatch.skipped projectId={} userId={} provider=telegram reason=telegram_connection_missing chatId={}",
                    project.getId(), project.getUser().getId(), project.getTelegramChatId());
            return;
        }

        try {
            log.info("event=alert.dispatch.started projectId={} userId={} provider=telegram telegramUserId={} chatId={} chatType={}",
                    project.getId(), project.getUser().getId(), connection.getTelegramUserId(),
                    project.getTelegramChatId(), project.getTelegramChatType());
            operation.send(connection);
            log.info("event=alert.dispatch.sent projectId={} userId={} provider=telegram telegramUserId={} chatId={}",
                    project.getId(), project.getUser().getId(), connection.getTelegramUserId(), project.getTelegramChatId());
        } catch (RuntimeException ex) {
            log.warn("event=alert.dispatch.failed projectId={} userId={} provider=telegram chatId={}",
                    project.getId(), project.getUser().getId(), project.getTelegramChatId(), ex);
        }
    }

    private Subscription loadSubscription(Project project) {
        if (project.getUser() == null) {
            return null;
        }
        return subscriptionRepo.findByUserId(project.getUser().getId()).orElse(null);
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private boolean isTelegramDirectMessage(String destinationType) {
        return "private".equalsIgnoreCase(destinationType) || "dm".equalsIgnoreCase(destinationType);
    }

    @FunctionalInterface
    private interface SlackSendOperation {
        void send(SlackWorkspaceConnection connection);
    }

    @FunctionalInterface
    private interface DiscordSendOperation {
        void send(DiscordConnection connection);
    }

    @FunctionalInterface
    private interface TelegramSendOperation {
        void send(TelegramConnection connection);
    }
}

package io.errly.backend.application.usecase.alert;

import io.errly.backend.domain.DiscordConnection;
import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.Plan;
import io.errly.backend.domain.Project;
import io.errly.backend.domain.SlackWorkspaceConnection;
import io.errly.backend.domain.Subscription;
import io.errly.backend.domain.TelegramConnection;
import io.errly.backend.domain.User;
import io.errly.backend.domain.port.DiscordConnectionRepositoryPort;
import io.errly.backend.domain.port.DiscordNotificationPort;
import io.errly.backend.domain.port.EmailNotificationPort;
import io.errly.backend.domain.port.SlackNotificationPort;
import io.errly.backend.domain.port.SlackWorkspaceConnectionRepositoryPort;
import io.errly.backend.domain.port.SubscriptionRepositoryPort;
import io.errly.backend.domain.port.TelegramConnectionRepositoryPort;
import io.errly.backend.domain.port.TelegramNotificationPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ProjectAlertNotifierTest {

    EmailNotificationPort emailPort;
    SlackNotificationPort slackPort;
    DiscordNotificationPort discordPort;
    TelegramNotificationPort telegramPort;
    SubscriptionRepositoryPort subscriptionRepo;
    SlackWorkspaceConnectionRepositoryPort slackRepo;
    DiscordConnectionRepositoryPort discordRepo;
    TelegramConnectionRepositoryPort telegramRepo;
    ProjectAlertNotifier notifier;

    @BeforeEach
    void setUp() {
        emailPort = mock(EmailNotificationPort.class);
        slackPort = mock(SlackNotificationPort.class);
        discordPort = mock(DiscordNotificationPort.class);
        telegramPort = mock(TelegramNotificationPort.class);
        subscriptionRepo = mock(SubscriptionRepositoryPort.class);
        slackRepo = mock(SlackWorkspaceConnectionRepositoryPort.class);
        discordRepo = mock(DiscordConnectionRepositoryPort.class);
        telegramRepo = mock(TelegramConnectionRepositoryPort.class);
        notifier = new ProjectAlertNotifier(emailPort, slackPort, discordPort, telegramPort, subscriptionRepo, slackRepo, discordRepo, telegramRepo);
    }

    @Test
    void sendsEmailAndSlackIndependentlyForNewErrorAlert() {
        Project project = paidProjectWithSlackAndEmail();
        ErrorDocument error = error("err-1");
        SlackWorkspaceConnection connection = connection("user-1", "xoxb-token");
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(subscription(Plan.PRO)));
        when(slackRepo.findByUserId("user-1")).thenReturn(Optional.of(connection));

        notifier.notifyNewError(project, error);

        verify(emailPort).sendNewErrorAlert(project, error);
        verify(slackPort).sendNewErrorAlert(project, error, connection);
    }

    @Test
    void sendsEmailSlackAndDiscordIndependentlyForNewErrorAlert() {
        Project project = paidProjectWithSlackDiscordAndEmail();
        ErrorDocument error = error("err-1");
        SlackWorkspaceConnection slackConnection = connection("user-1", "xoxb-token");
        DiscordConnection discordConnection = discordConnection("user-1", "discord-access-token");
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(subscription(Plan.PRO)));
        when(slackRepo.findByUserId("user-1")).thenReturn(Optional.of(slackConnection));
        when(discordRepo.findByUserId("user-1")).thenReturn(Optional.of(discordConnection));

        notifier.notifyNewError(project, error);

        verify(emailPort).sendNewErrorAlert(project, error);
        verify(slackPort).sendNewErrorAlert(project, error, slackConnection);
        verify(discordPort).sendNewErrorAlert(project, error, discordConnection);
    }

    @Test
    void sendsTelegramAlongsideOtherChannelsForNewErrorAlert() {
        Project project = paidProjectWithSlackDiscordTelegramAndEmail();
        ErrorDocument error = error("err-1");
        SlackWorkspaceConnection slackConnection = connection("user-1", "xoxb-token");
        DiscordConnection discordConnection = discordConnection("user-1", "discord-access-token");
        TelegramConnection telegramConnection = telegramConnection("user-1", "tg-1");
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(subscription(Plan.PRO)));
        when(slackRepo.findByUserId("user-1")).thenReturn(Optional.of(slackConnection));
        when(discordRepo.findByUserId("user-1")).thenReturn(Optional.of(discordConnection));
        when(telegramRepo.findByUserId("user-1")).thenReturn(Optional.of(telegramConnection));

        notifier.notifyNewError(project, error);

        verify(emailPort).sendNewErrorAlert(project, error);
        verify(slackPort).sendNewErrorAlert(project, error, slackConnection);
        verify(discordPort).sendNewErrorAlert(project, error, discordConnection);
        verify(telegramPort).sendNewErrorAlert(project, error, telegramConnection);
    }

    @Test
    void swallowsSlackFailureAndStillSendsEmail() {
        Project project = paidProjectWithSlackAndEmail();
        ErrorDocument error = error("err-1");
        SlackWorkspaceConnection connection = connection("user-1", "xoxb-token");
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(subscription(Plan.PRO)));
        when(slackRepo.findByUserId("user-1")).thenReturn(Optional.of(connection));
        doThrow(new RuntimeException("slack down")).when(slackPort).sendNewErrorAlert(project, error, connection);

        notifier.notifyNewError(project, error);

        verify(emailPort).sendNewErrorAlert(project, error);
        verify(slackPort).sendNewErrorAlert(project, error, connection);
    }

    @Test
    void swallowsDiscordFailureAndStillSendsEmailAndSlack() {
        Project project = paidProjectWithSlackDiscordAndEmail();
        ErrorDocument error = error("err-1");
        SlackWorkspaceConnection slackConnection = connection("user-1", "xoxb-token");
        DiscordConnection discordConnection = discordConnection("user-1", "discord-access-token");
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(subscription(Plan.PRO)));
        when(slackRepo.findByUserId("user-1")).thenReturn(Optional.of(slackConnection));
        when(discordRepo.findByUserId("user-1")).thenReturn(Optional.of(discordConnection));
        doThrow(new RuntimeException("discord down")).when(discordPort).sendNewErrorAlert(project, error, discordConnection);

        notifier.notifyNewError(project, error);

        verify(emailPort).sendNewErrorAlert(project, error);
        verify(slackPort).sendNewErrorAlert(project, error, slackConnection);
        verify(discordPort).sendNewErrorAlert(project, error, discordConnection);
    }

    @Test
    void swallowsTelegramFailureAndStillSendsOtherChannels() {
        Project project = paidProjectWithSlackDiscordTelegramAndEmail();
        ErrorDocument error = error("err-1");
        SlackWorkspaceConnection slackConnection = connection("user-1", "xoxb-token");
        DiscordConnection discordConnection = discordConnection("user-1", "discord-access-token");
        TelegramConnection telegramConnection = telegramConnection("user-1", "tg-1");
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(subscription(Plan.PRO)));
        when(slackRepo.findByUserId("user-1")).thenReturn(Optional.of(slackConnection));
        when(discordRepo.findByUserId("user-1")).thenReturn(Optional.of(discordConnection));
        when(telegramRepo.findByUserId("user-1")).thenReturn(Optional.of(telegramConnection));
        doThrow(new RuntimeException("telegram down")).when(telegramPort).sendNewErrorAlert(project, error, telegramConnection);

        notifier.notifyNewError(project, error);

        verify(emailPort).sendNewErrorAlert(project, error);
        verify(slackPort).sendNewErrorAlert(project, error, slackConnection);
        verify(discordPort).sendNewErrorAlert(project, error, discordConnection);
        verify(telegramPort).sendNewErrorAlert(project, error, telegramConnection);
    }

    @Test
    void sendsSlackWhenEmailIsDisabledButSlackIsEnabled() {
        Project project = paidProjectWithSlackOnly();
        ErrorDocument error = error("err-1");
        SlackWorkspaceConnection connection = connection("user-1", "xoxb-token");
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(subscription(Plan.PRO)));
        when(slackRepo.findByUserId("user-1")).thenReturn(Optional.of(connection));

        notifier.notifyNewError(project, error);

        verifyNoInteractions(emailPort);
        verify(slackPort).sendNewErrorAlert(project, error, connection);
    }

    @Test
    void sendsFreeNewErrorEmailWhileQuotaIsAvailable() {
        Project project = freeProjectWithEmail();
        ErrorDocument error = error("err-1");
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(subscription(Plan.FREE)));

        notifier.notifyNewError(project, error);

        verify(emailPort).sendNewErrorAlert(project, error);
        verifyNoInteractions(slackPort);
    }

    @Test
    void skipsFreeEmailAlertWhenMonthlyQuotaIsReached() {
        Project project = freeProjectWithEmail();
        ErrorDocument error = error("err-1");
        Subscription subscription = subscription(Plan.FREE);
        subscription.setEmailAlertCountCurrentPeriod(20);
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(subscription));

        notifier.notifyNewError(project, error);

        verifyNoInteractions(emailPort);
        verifyNoInteractions(slackPort);
    }

    @Test
    void skipsTelegramWhenConnectionIsMissing() {
        Project project = paidProjectWithTelegramOnly();
        ErrorDocument error = error("err-1");
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(subscription(Plan.PRO)));
        when(telegramRepo.findByUserId("user-1")).thenReturn(Optional.empty());

        notifier.notifyNewError(project, error);

        verifyNoInteractions(telegramPort);
    }

    @Test
    void skipsTelegramWhenDestinationIsMissing() {
        Project project = paidProjectBase();
        project.setTelegramAlertsEnabled(true);
        ErrorDocument error = error("err-1");
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(subscription(Plan.PRO)));

        notifier.notifyNewError(project, error);

        verifyNoInteractions(telegramRepo);
        verifyNoInteractions(telegramPort);
    }

    @Test
    void skipsTelegramWhenFreePlanUsesNonDmDestination() {
        Project project = freeProjectWithTelegram("group");
        ErrorDocument error = error("err-1");
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(subscription(Plan.FREE)));

        notifier.notifyNewError(project, error);

        verifyNoInteractions(telegramRepo);
        verifyNoInteractions(telegramPort);
    }

    @Test
    void sendsTelegramForSpikeAndResolvedReturnedAlerts() {
        Project project = paidProjectWithTelegramOnly();
        ErrorDocument error = error("err-1");
        TelegramConnection telegramConnection = telegramConnection("user-1", "tg-1");
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(subscription(Plan.PRO)));
        when(telegramRepo.findByUserId("user-1")).thenReturn(Optional.of(telegramConnection));

        notifier.notifySpike(project, error);
        notifier.notifyResolvedReturned(project, error);

        verify(telegramPort).sendSpikeAlert(project, error, telegramConnection);
        verify(telegramPort).sendResolvedReturnedAlert(project, error, telegramConnection);
    }

    private Project paidProjectWithSlackAndEmail() {
        Project project = paidProjectBase();
        project.setAlertEmailsEnabled(true);
        project.setAlertEmails(List.of("dev@example.com"));
        project.setSlackAlertsEnabled(true);
        project.setSlackChannelId("C123");
        project.setSlackChannelName("backend-alerts");
        return project;
    }

    private Project paidProjectWithSlackOnly() {
        Project project = paidProjectBase();
        project.setAlertEmailsEnabled(false);
        project.setAlertEmails(List.of());
        project.setSlackAlertsEnabled(true);
        project.setSlackChannelId("C123");
        project.setSlackChannelName("backend-alerts");
        return project;
    }

    private Project paidProjectWithSlackDiscordAndEmail() {
        Project project = paidProjectWithSlackAndEmail();
        project.setDiscordAlertsEnabled(true);
        project.setDiscordGuildId("G123");
        project.setDiscordGuildName("Errly Guild");
        project.setDiscordChannelId("D456");
        project.setDiscordChannelName("prod-errors");
        return project;
    }

    private Project paidProjectWithSlackDiscordTelegramAndEmail() {
        Project project = paidProjectWithSlackDiscordAndEmail();
        project.setTelegramAlertsEnabled(true);
        project.setTelegramChatId("chat-1");
        project.setTelegramChatTitle("Backend Alerts");
        project.setTelegramChatType("private");
        return project;
    }

    private Project paidProjectWithTelegramOnly() {
        Project project = paidProjectBase();
        project.setAlertEmailsEnabled(false);
        project.setAlertEmails(List.of());
        project.setTelegramAlertsEnabled(true);
        project.setTelegramChatId("chat-1");
        project.setTelegramChatTitle("Backend Alerts");
        project.setTelegramChatType("private");
        return project;
    }

    private Project freeProjectWithEmail() {
        Project project = paidProjectBase();
        project.setAlertEmailsEnabled(true);
        project.setAlertEmails(List.of("dev@example.com"));
        project.setSlackAlertsEnabled(false);
        return project;
    }

    private Project freeProjectWithTelegram(String destinationType) {
        Project project = paidProjectBase();
        project.setAlertEmailsEnabled(false);
        project.setAlertEmails(List.of());
        project.setTelegramAlertsEnabled(true);
        project.setTelegramChatId("chat-1");
        project.setTelegramChatTitle("Backend Alerts");
        project.setTelegramChatType(destinationType);
        return project;
    }

    private Project paidProjectBase() {
        Project project = new Project();
        User user = new User();
        user.setEmail("user@example.com");
        try {
            var field = User.class.getDeclaredField("id");
            field.setAccessible(true);
            field.set(user, "user-1");
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        project.setUser(user);
        project.setName("Checkout API");
        return project;
    }

    private Subscription subscription(Plan plan) {
        Subscription subscription = new Subscription();
        subscription.setUserId("user-1");
        subscription.setPlan(plan);
        subscription.setBillingAnchorDay(1);
        subscription.setCurrentPeriodStart(LocalDate.now());
        subscription.setCurrentPeriodEnd(LocalDate.now().plusMonths(1));
        return subscription;
    }

    private SlackWorkspaceConnection connection(String userId, String botToken) {
        SlackWorkspaceConnection connection = new SlackWorkspaceConnection();
        connection.setUserId(userId);
        connection.setSlackTeamId("T1");
        connection.setSlackTeamName("Errly Workspace");
        connection.setBotAccessToken(botToken);
        connection.setBotUserId("B1");
        return connection;
    }

    private DiscordConnection discordConnection(String userId, String accessToken) {
        DiscordConnection connection = new DiscordConnection();
        connection.setUserId(userId);
        connection.setDiscordUserId("discord-user-1");
        connection.setUsername("errly-dev");
        connection.setAccessToken(accessToken);
        connection.setTokenType("Bearer");
        return connection;
    }

    private TelegramConnection telegramConnection(String userId, String telegramUserId) {
        TelegramConnection connection = new TelegramConnection();
        connection.setUserId(userId);
        connection.setTelegramUserId(telegramUserId);
        connection.setTelegramUsername("errly_user");
        return connection;
    }

    private ErrorDocument error(String id) {
        ErrorDocument error = new ErrorDocument();
        error.setId(id);
        error.setExceptionClass("java.lang.IllegalStateException");
        error.setMessage("boom");
        return error;
    }
}

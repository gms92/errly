package io.errly.backend.application.usecase.alert;

import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.Plan;
import io.errly.backend.domain.Project;
import io.errly.backend.domain.SlackWorkspaceConnection;
import io.errly.backend.domain.Subscription;
import io.errly.backend.domain.User;
import io.errly.backend.domain.port.EmailNotificationPort;
import io.errly.backend.domain.port.SlackNotificationPort;
import io.errly.backend.domain.port.SlackWorkspaceConnectionRepositoryPort;
import io.errly.backend.domain.port.SubscriptionRepositoryPort;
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
    SubscriptionRepositoryPort subscriptionRepo;
    SlackWorkspaceConnectionRepositoryPort slackRepo;
    ProjectAlertNotifier notifier;

    @BeforeEach
    void setUp() {
        emailPort = mock(EmailNotificationPort.class);
        slackPort = mock(SlackNotificationPort.class);
        subscriptionRepo = mock(SubscriptionRepositoryPort.class);
        slackRepo = mock(SlackWorkspaceConnectionRepositoryPort.class);
        notifier = new ProjectAlertNotifier(emailPort, slackPort, subscriptionRepo, slackRepo);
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
        subscription.setEmailAlertCountCurrentPeriod(50);
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(subscription));

        notifier.notifyNewError(project, error);

        verifyNoInteractions(emailPort);
        verifyNoInteractions(slackPort);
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

    private Project freeProjectWithEmail() {
        Project project = paidProjectBase();
        project.setAlertEmailsEnabled(true);
        project.setAlertEmails(List.of("dev@example.com"));
        project.setSlackAlertsEnabled(false);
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

    private ErrorDocument error(String id) {
        ErrorDocument error = new ErrorDocument();
        error.setId(id);
        error.setExceptionClass("java.lang.IllegalStateException");
        error.setMessage("boom");
        return error;
    }
}

package io.errly.backend.application.usecase.project;

import io.errly.backend.domain.Plan;
import io.errly.backend.domain.Project;
import io.errly.backend.domain.DiscordConnection;
import io.errly.backend.domain.SlackWorkspaceConnection;
import io.errly.backend.domain.Subscription;
import io.errly.backend.domain.TelegramConnection;
import io.errly.backend.domain.User;
import io.errly.backend.domain.port.DiscordConnectionRepositoryPort;
import io.errly.backend.domain.port.ProjectRepositoryPort;
import io.errly.backend.domain.port.SlackWorkspaceConnectionRepositoryPort;
import io.errly.backend.domain.port.SubscriptionRepositoryPort;
import io.errly.backend.domain.port.TelegramConnectionRepositoryPort;
import io.errly.backend.infrastructure.discord.DiscordApiClient;
import io.errly.backend.infrastructure.slack.SlackApiClient;
import io.errly.backend.infrastructure.slack.SlackProperties;
import io.errly.backend.infrastructure.telegram.TelegramApiClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

class UpdateAlertSettingsUseCaseTest {

    ProjectRepositoryPort projectRepo;
    SubscriptionRepositoryPort subscriptionRepo;
    SlackWorkspaceConnectionRepositoryPort slackRepo;
    DiscordConnectionRepositoryPort discordRepo;
    TelegramConnectionRepositoryPort telegramRepo;
    SlackApiClient slackApiClient;
    DiscordApiClient discordApiClient;
    TelegramApiClient telegramApiClient;
    UpdateAlertSettingsUseCase useCase;

    // helper to create a User with a known id using reflection
    private User userWithId(String id) {
        User u = new User();
        u.setEmail(id + "@test.com");
        try {
            var field = User.class.getDeclaredField("id");
            field.setAccessible(true);
            field.set(u, id);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        return u;
    }

    @BeforeEach
    void setUp() {
        projectRepo = mock(ProjectRepositoryPort.class);
        subscriptionRepo = mock(SubscriptionRepositoryPort.class);
        slackRepo = mock(SlackWorkspaceConnectionRepositoryPort.class);
        discordRepo = mock(DiscordConnectionRepositoryPort.class);
        telegramRepo = mock(TelegramConnectionRepositoryPort.class);
        slackApiClient = mock(SlackApiClient.class);
        discordApiClient = mock(DiscordApiClient.class);
        telegramApiClient = mock(TelegramApiClient.class);
        useCase = new UpdateAlertSettingsUseCase(
                projectRepo,
                subscriptionRepo,
                slackRepo,
                discordRepo,
                telegramRepo,
                slackApiClient,
                discordApiClient,
                telegramApiClient,
                new SlackProperties(false, "", "", "", "", "", false, "TLOCAL", "Local Workspace")
        );
        when(projectRepo.save(any())).thenAnswer(i -> i.getArgument(0));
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

    private SlackWorkspaceConnection slackConnection(String userId, String teamId) {
        SlackWorkspaceConnection connection = new SlackWorkspaceConnection();
        connection.setUserId(userId);
        connection.setSlackTeamId(teamId);
        connection.setSlackTeamName("Errly Workspace");
        connection.setBotAccessToken("xoxb-token");
        connection.setBotUserId("B1");
        return connection;
    }

    private DiscordConnection discordConnection(String userId, String discordUserId) {
        DiscordConnection connection = new DiscordConnection();
        connection.setUserId(userId);
        connection.setDiscordUserId(discordUserId);
        connection.setAccessToken("discord-access-token");
        connection.setRefreshToken("discord-refresh-token");
        connection.setTokenType("Bearer");
        connection.setScope("identify guilds");
        return connection;
    }

    private TelegramConnection telegramConnection(String userId, String telegramUserId) {
        TelegramConnection connection = new TelegramConnection();
        connection.setUserId(userId);
        connection.setTelegramUserId(telegramUserId);
        connection.setTelegramUsername("errly_user");
        return connection;
    }

    @Test
    void updatesAlertSettingsWhenOwner() {
        User owner = userWithId("user-1");
        Project project = new Project();
        project.setUser(owner);
        when(projectRepo.findById("proj-1")).thenReturn(Optional.of(project));
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(subscription(Plan.FREE)));

        useCase.execute(new UpdateAlertSettingsUseCase.Input(
                "proj-1", "user-1", true, List.of("alert@test.com"), null, null, null,
                null, null, null, null, null,
                null, null, null, null
        ));

        verify(projectRepo).save(argThat(p ->
                p.isAlertEmailsEnabled()
                        && p.getAlertEmails().contains("alert@test.com")
        ));
    }

    @Test
    void updatesSlackSettingsWhenOwnerAndPaidPlan() {
        User owner = userWithId("user-1");
        Project project = new Project();
        project.setUser(owner);
        when(projectRepo.findById("proj-1")).thenReturn(Optional.of(project));
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(subscription(Plan.PRO)));
        when(slackRepo.findByUserId("user-1")).thenReturn(Optional.of(slackConnection("user-1", "T1")));
        when(slackApiClient.listChannels("xoxb-token")).thenReturn(List.of(
                new SlackApiClient.Channel("C123", "backend-alerts")
        ));

        useCase.execute(new UpdateAlertSettingsUseCase.Input(
                "proj-1",
                "user-1",
                true,
                List.of("alert@test.com"),
                true,
                "C123",
                "backend-alerts",
                null, null, null, null, null,
                null, null, null, null
        ));

        verify(projectRepo).save(argThat(p ->
                p.isSlackAlertsEnabled()
                        && "C123".equals(p.getSlackChannelId())
                        && "backend-alerts".equals(p.getSlackChannelName())
        ));
    }

    @Test
    void updatingOnlySlackSettingsPreservesExistingEmailAndDiscordSettings() {
        User owner = userWithId("user-1");
        Project project = new Project();
        project.setUser(owner);
        project.setAlertEmailsEnabled(true);
        project.setAlertEmails(List.of("existing@test.com"));
        project.setDiscordAlertsEnabled(true);
        project.setDiscordGuildId("G123");
        project.setDiscordGuildName("Errly Guild");
        project.setDiscordChannelId("D456");
        project.setDiscordChannelName("prod-errors");
        when(projectRepo.findById("proj-1")).thenReturn(Optional.of(project));
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(subscription(Plan.PRO)));
        when(slackRepo.findByUserId("user-1")).thenReturn(Optional.of(slackConnection("user-1", "T1")));
        when(slackApiClient.listChannels("xoxb-token")).thenReturn(List.of(
                new SlackApiClient.Channel("C123", "backend-alerts")
        ));

        useCase.execute(new UpdateAlertSettingsUseCase.Input(
                "proj-1",
                "user-1",
                null,
                null,
                true,
                "C123",
                "backend-alerts",
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null
        ));

        verify(projectRepo).save(argThat(p ->
                p.isAlertEmailsEnabled()
                        && List.of("existing@test.com").equals(p.getAlertEmails())
                        && p.isSlackAlertsEnabled()
                        && "C123".equals(p.getSlackChannelId())
                        && "backend-alerts".equals(p.getSlackChannelName())
                        && p.isDiscordAlertsEnabled()
                        && "G123".equals(p.getDiscordGuildId())
                        && "Errly Guild".equals(p.getDiscordGuildName())
                        && "D456".equals(p.getDiscordChannelId())
                        && "prod-errors".equals(p.getDiscordChannelName())
        ));
    }

    @Test
    void allowsPersistingSlackEnablementIntentWithoutChannelSelection() {
        User owner = userWithId("user-1");
        Project project = new Project();
        project.setUser(owner);
        when(projectRepo.findById("proj-1")).thenReturn(Optional.of(project));
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(subscription(Plan.PRO)));

        useCase.execute(new UpdateAlertSettingsUseCase.Input(
                "proj-1",
                "user-1",
                null,
                null,
                true,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null
        ));

        verify(projectRepo).save(argThat(p ->
                p.isSlackAlertsEnabled()
                        && p.getSlackChannelId() == null
                        && p.getSlackChannelName() == null
        ));
    }

    @Test
    void rejectsSlackSettingsForFreePlan() {
        User owner = userWithId("user-1");
        Project project = new Project();
        project.setUser(owner);
        when(projectRepo.findById("proj-1")).thenReturn(Optional.of(project));
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(subscription(Plan.FREE)));

        assertThatThrownBy(() -> useCase.execute(new UpdateAlertSettingsUseCase.Input(
                "proj-1", "user-1", true, List.of("alert@test.com"), true, "C123", "backend-alerts",
                null, null, null, null, null,
                null, null, null, null
        ))).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("paid plan");
    }

    @Test
    void rejectsMoreThanOneAlertEmailForFreePlan() {
        User owner = userWithId("user-1");
        Project project = new Project();
        project.setUser(owner);
        when(projectRepo.findById("proj-1")).thenReturn(Optional.of(project));
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(subscription(Plan.FREE)));

        assertThatThrownBy(() -> useCase.execute(new UpdateAlertSettingsUseCase.Input(
                "proj-1", "user-1", true, List.of("one@test.com", "two@test.com"), null, null, null,
                null, null, null, null, null,
                null, null, null, null
        ))).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("recipient limit");
    }

    @Test
    void rejectsSlackEnablementWithoutWorkspaceConnection() {
        User owner = userWithId("user-1");
        Project project = new Project();
        project.setUser(owner);
        when(projectRepo.findById("proj-1")).thenReturn(Optional.of(project));
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(subscription(Plan.PRO)));
        when(slackRepo.findByUserId("user-1")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> useCase.execute(new UpdateAlertSettingsUseCase.Input(
                "proj-1", "user-1", true, List.of("alert@test.com"), true, "C123", "backend-alerts",
                null, null, null, null, null,
                null, null, null, null
        ))).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("workspace");
    }

    @Test
    void allowsSlackEnablementWithoutPersistedWorkspaceWhenLocalFakeIsEnabled() {
        useCase = new UpdateAlertSettingsUseCase(
                projectRepo,
                subscriptionRepo,
                slackRepo,
                discordRepo,
                telegramRepo,
                slackApiClient,
                discordApiClient,
                telegramApiClient,
                new SlackProperties(false, "", "", "", "", "", true, "TLOCAL", "Local Workspace")
        );
        User owner = userWithId("user-1");
        Project project = new Project();
        project.setUser(owner);
        when(projectRepo.findById("proj-1")).thenReturn(Optional.of(project));
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(subscription(Plan.PRO)));
        when(slackRepo.findByUserId("user-1")).thenReturn(Optional.empty());

        useCase.execute(new UpdateAlertSettingsUseCase.Input(
                "proj-1", "user-1", true, List.of("alert@test.com"), true, "CLOCALDEV1", "local-alerts",
                null, null, null, null, null,
                null, null, null, null
        ));

        verify(projectRepo).save(argThat(p ->
                p.isSlackAlertsEnabled()
                        && "CLOCALDEV1".equals(p.getSlackChannelId())
                        && "local-alerts".equals(p.getSlackChannelName())
        ));
    }

    @Test
    void updatesDiscordSettingsWhenOwnerAndPaidPlan() {
        User owner = userWithId("user-1");
        Project project = new Project();
        project.setUser(owner);
        when(projectRepo.findById("proj-1")).thenReturn(Optional.of(project));
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(subscription(Plan.PRO)));
        when(discordRepo.findByUserId("user-1")).thenReturn(Optional.of(discordConnection("user-1", "discord-user-1")));
        when(discordApiClient.listGuilds("discord-access-token")).thenReturn(List.of(
                new DiscordApiClient.Guild("G123", "Errly Guild")
        ));
        when(discordApiClient.listGuildChannels("discord-access-token", "G123")).thenReturn(List.of(
                new DiscordApiClient.Channel("D456", "prod-errors", 0)
        ));

        useCase.execute(new UpdateAlertSettingsUseCase.Input(
                "proj-1",
                "user-1",
                true,
                List.of("alert@test.com"),
                null,
                null,
                null,
                true,
                "G123",
                "Errly Guild",
                "D456",
                "prod-errors",
                null,
                null,
                null,
                null
        ));

        verify(projectRepo).save(argThat(p ->
                p.isDiscordAlertsEnabled()
                        && "G123".equals(p.getDiscordGuildId())
                        && "Errly Guild".equals(p.getDiscordGuildName())
                        && "D456".equals(p.getDiscordChannelId())
                        && "prod-errors".equals(p.getDiscordChannelName())
        ));
    }

    @Test
    void allowsPersistingDiscordEnablementIntentWithoutGuildAndChannelSelection() {
        User owner = userWithId("user-1");
        Project project = new Project();
        project.setUser(owner);
        when(projectRepo.findById("proj-1")).thenReturn(Optional.of(project));
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(subscription(Plan.PRO)));

        useCase.execute(new UpdateAlertSettingsUseCase.Input(
                "proj-1",
                "user-1",
                null,
                null,
                null,
                null,
                null,
                true,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null
        ));

        verify(projectRepo).save(argThat(p ->
                p.isDiscordAlertsEnabled()
                        && p.getDiscordGuildId() == null
                        && p.getDiscordGuildName() == null
                        && p.getDiscordChannelId() == null
                        && p.getDiscordChannelName() == null
        ));
    }

    @Test
    void normalizesTypedSlackChannelNameAndSavesCanonicalChannel() {
        User owner = userWithId("user-1");
        Project project = new Project();
        project.setUser(owner);
        when(projectRepo.findById("proj-1")).thenReturn(Optional.of(project));
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(subscription(Plan.PRO)));
        when(slackRepo.findByUserId("user-1")).thenReturn(Optional.of(slackConnection("user-1", "T1")));
        when(slackApiClient.listChannels("xoxb-token")).thenReturn(List.of(
                new SlackApiClient.Channel("C123", "backend-alerts"),
                new SlackApiClient.Channel("C999", "private-incidents")
        ));

        useCase.execute(new UpdateAlertSettingsUseCase.Input(
                "proj-1", "user-1", true, List.of("alert@test.com"),
                true, null, "  #BACKEND-ALERTS  ",
                null, null, null, null, null,
                null, null, null, null
        ));

        verify(projectRepo).save(argThat(p ->
                p.isSlackAlertsEnabled()
                        && "C123".equals(p.getSlackChannelId())
                        && "backend-alerts".equals(p.getSlackChannelName())
        ));
    }

    @Test
    void rejectsUnknownTypedSlackChannel() {
        User owner = userWithId("user-1");
        Project project = new Project();
        project.setUser(owner);
        when(projectRepo.findById("proj-1")).thenReturn(Optional.of(project));
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(subscription(Plan.PRO)));
        when(slackRepo.findByUserId("user-1")).thenReturn(Optional.of(slackConnection("user-1", "T1")));
        when(slackApiClient.listChannels("xoxb-token")).thenReturn(List.of(
                new SlackApiClient.Channel("C123", "backend-alerts")
        ));

        assertThatThrownBy(() -> useCase.execute(new UpdateAlertSettingsUseCase.Input(
                "proj-1", "user-1", true, List.of("alert@test.com"),
                true, null, "missing-channel",
                null, null, null, null, null,
                null, null, null, null
        ))).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Slack channel not found");
    }

    @Test
    void rejectsDiscordEnablementWithoutConnection() {
        User owner = userWithId("user-1");
        Project project = new Project();
        project.setUser(owner);
        when(projectRepo.findById("proj-1")).thenReturn(Optional.of(project));
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(subscription(Plan.PRO)));
        when(discordRepo.findByUserId("user-1")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> useCase.execute(new UpdateAlertSettingsUseCase.Input(
                "proj-1", "user-1", true, List.of("alert@test.com"),
                null, null, null,
                true, "G123", "Errly Guild", "D456", "prod-errors",
                null, null, null, null
        ))).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Discord connection");
    }

    @Test
    void rejectsDiscordEnablementWithoutChannel() {
        User owner = userWithId("user-1");
        Project project = new Project();
        project.setUser(owner);
        when(projectRepo.findById("proj-1")).thenReturn(Optional.of(project));
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(subscription(Plan.PRO)));
        when(discordRepo.findByUserId("user-1")).thenReturn(Optional.of(discordConnection("user-1", "discord-user-1")));

        assertThatThrownBy(() -> useCase.execute(new UpdateAlertSettingsUseCase.Input(
                "proj-1", "user-1", true, List.of("alert@test.com"),
                null, null, null,
                true, "G123", "Errly Guild", null, null,
                null, null, null, null
        ))).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Discord channel");
    }

    @Test
    void rejectsUnknownDiscordGuild() {
        User owner = userWithId("user-1");
        Project project = new Project();
        project.setUser(owner);
        when(projectRepo.findById("proj-1")).thenReturn(Optional.of(project));
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(subscription(Plan.PRO)));
        when(discordRepo.findByUserId("user-1")).thenReturn(Optional.of(discordConnection("user-1", "discord-user-1")));
        when(discordApiClient.listGuilds("discord-access-token")).thenReturn(List.of(
                new DiscordApiClient.Guild("G999", "Ops Guild")
        ));

        assertThatThrownBy(() -> useCase.execute(new UpdateAlertSettingsUseCase.Input(
                "proj-1", "user-1", true, List.of("alert@test.com"),
                null, null, null,
                true, "G123", "Errly Guild", "D456", "prod-errors",
                null, null, null, null
        ))).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Discord guild not found");
    }

    @Test
    void rejectsUnknownDiscordChannelForSelectedGuild() {
        User owner = userWithId("user-1");
        Project project = new Project();
        project.setUser(owner);
        when(projectRepo.findById("proj-1")).thenReturn(Optional.of(project));
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(subscription(Plan.PRO)));
        when(discordRepo.findByUserId("user-1")).thenReturn(Optional.of(discordConnection("user-1", "discord-user-1")));
        when(discordApiClient.listGuilds("discord-access-token")).thenReturn(List.of(
                new DiscordApiClient.Guild("G123", "Errly Guild")
        ));
        when(discordApiClient.listGuildChannels("discord-access-token", "G123")).thenReturn(List.of(
                new DiscordApiClient.Channel("D999", "ops-errors", 0)
        ));

        assertThatThrownBy(() -> useCase.execute(new UpdateAlertSettingsUseCase.Input(
                "proj-1", "user-1", true, List.of("alert@test.com"),
                null, null, null,
                true, "G123", "Errly Guild", "D456", "prod-errors",
                null, null, null, null
        ))).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Discord channel not found");
    }

    @Test
    void updatesTelegramSettingsWhenDestinationExistsForProPlan() {
        User owner = userWithId("user-1");
        Project project = new Project();
        project.setUser(owner);
        when(projectRepo.findById("proj-1")).thenReturn(Optional.of(project));
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(subscription(Plan.PRO)));
        when(telegramRepo.findByUserId("user-1")).thenReturn(Optional.of(telegramConnection("user-1", "tg-1")));
        when(telegramApiClient.listDestinations("tg-1")).thenReturn(List.of(
                new TelegramApiClient.Destination("chat-1", "Backend Alerts", "group"),
                new TelegramApiClient.Destination("chat-2", "SRE Direct", "private")
        ));

        useCase.execute(new UpdateAlertSettingsUseCase.Input(
                "proj-1", "user-1", null, null,
                null, null, null,
                null, null, null, null, null,
                true, "chat-1", "Backend Alerts", "group"
        ));

        verify(projectRepo).save(argThat(p ->
                p.isTelegramAlertsEnabled()
                        && "chat-1".equals(p.getTelegramChatId())
                        && "Backend Alerts".equals(p.getTelegramChatTitle())
                        && "group".equals(p.getTelegramChatType())
        ));
    }

    @Test
    void rejectsTelegramGroupDestinationForFreePlan() {
        User owner = userWithId("user-1");
        Project project = new Project();
        project.setUser(owner);
        when(projectRepo.findById("proj-1")).thenReturn(Optional.of(project));
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(subscription(Plan.FREE)));
        when(telegramRepo.findByUserId("user-1")).thenReturn(Optional.of(telegramConnection("user-1", "tg-1")));
        when(telegramApiClient.listDestinations("tg-1")).thenReturn(List.of(
                new TelegramApiClient.Destination("chat-1", "Backend Alerts", "group")
        ));

        assertThatThrownBy(() -> useCase.execute(new UpdateAlertSettingsUseCase.Input(
                "proj-1", "user-1", null, null,
                null, null, null,
                null, null, null, null, null,
                true, "chat-1", "Backend Alerts", "group"
        ))).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Free plan")
                .hasMessageContaining("direct messages");
    }

    @Test
    void preservesSlackAndDiscordSettingsWhenUpdatingOnlyTelegram() {
        User owner = userWithId("user-1");
        Project project = new Project();
        project.setUser(owner);
        project.setSlackAlertsEnabled(true);
        project.setSlackChannelId("C123");
        project.setSlackChannelName("backend-alerts");
        project.setDiscordAlertsEnabled(true);
        project.setDiscordGuildId("G123");
        project.setDiscordGuildName("Errly Guild");
        project.setDiscordChannelId("D456");
        project.setDiscordChannelName("prod-errors");
        when(projectRepo.findById("proj-1")).thenReturn(Optional.of(project));
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(subscription(Plan.PRO)));
        when(telegramRepo.findByUserId("user-1")).thenReturn(Optional.of(telegramConnection("user-1", "tg-1")));
        when(telegramApiClient.listDestinations("tg-1")).thenReturn(List.of(
                new TelegramApiClient.Destination("chat-2", "SRE Direct", "private")
        ));

        useCase.execute(new UpdateAlertSettingsUseCase.Input(
                "proj-1", "user-1", null, null,
                null, null, null,
                null, null, null, null, null,
                true, "chat-2", "SRE Direct", "private"
        ));

        verify(projectRepo).save(argThat(p ->
                p.isSlackAlertsEnabled()
                        && "C123".equals(p.getSlackChannelId())
                        && "backend-alerts".equals(p.getSlackChannelName())
                        && p.isDiscordAlertsEnabled()
                        && "G123".equals(p.getDiscordGuildId())
                        && "Errly Guild".equals(p.getDiscordGuildName())
                        && "D456".equals(p.getDiscordChannelId())
                        && "prod-errors".equals(p.getDiscordChannelName())
                        && p.isTelegramAlertsEnabled()
                        && "chat-2".equals(p.getTelegramChatId())
                        && "SRE Direct".equals(p.getTelegramChatTitle())
                        && "private".equals(p.getTelegramChatType())
        ));
    }

    @Test
    void throws403WhenNotOwner() {
        User owner = userWithId("user-2");
        Project project = new Project();
        project.setUser(owner);
        when(projectRepo.findById("proj-1")).thenReturn(Optional.of(project));

        assertThatThrownBy(() -> useCase.execute(new UpdateAlertSettingsUseCase.Input(
                "proj-1", "user-1", true, List.of(), null, null, null,
                null, null, null, null, null,
                null, null, null, null
        ))).isInstanceOf(SecurityException.class);
    }

    @Test
    void throws404WhenProjectNotFound() {
        when(projectRepo.findById("proj-1")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> useCase.execute(new UpdateAlertSettingsUseCase.Input(
                "proj-1", "user-1", true, List.of(), null, null, null,
                null, null, null, null, null,
                null, null, null, null
        ))).isInstanceOf(IllegalArgumentException.class);
    }
}

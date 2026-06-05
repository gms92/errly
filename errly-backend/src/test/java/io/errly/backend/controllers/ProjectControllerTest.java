package io.errly.backend.controllers;

import io.errly.backend.application.usecase.project.CreateProjectUseCase;
import io.errly.backend.application.usecase.project.DeleteProjectUseCase;
import io.errly.backend.application.usecase.project.ListUserProjectsUseCase;
import io.errly.backend.application.usecase.discord.GetDiscordConnectionSummaryUseCase;
import io.errly.backend.application.usecase.slack.GetSlackWorkspaceSummaryUseCase;
import io.errly.backend.application.usecase.telegram.GetTelegramConnectionSummaryUseCase;
import io.errly.backend.config.RateLimitingConfig;
import io.errly.backend.domain.Plan;
import io.errly.backend.domain.Project;
import io.errly.backend.domain.Subscription;
import io.errly.backend.domain.User;
import io.errly.backend.domain.port.SubscriptionRepositoryPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@WebMvcTest(
        controllers = ProjectController.class,
        excludeAutoConfiguration = UserDetailsServiceAutoConfiguration.class,
        properties = "app.base-url=http://178.105.37.170:8080"
)
@Import(ProjectControllerTest.TestSecurityConfig.class)
class ProjectControllerTest {

    @TestConfiguration
    @EnableWebSecurity
    static class TestSecurityConfig {
        @Bean
        SecurityFilterChain testFilterChain(HttpSecurity http) throws Exception {
            http.csrf(csrf -> csrf.disable())
                    .authorizeHttpRequests(auth -> auth.anyRequest().permitAll());
            return http.build();
        }
    }

    @Autowired
    MockMvc mockMvc;

    @MockBean
    CreateProjectUseCase createProjectUseCase;

    @MockBean
    ListUserProjectsUseCase listProjectsUseCase;

    @MockBean
    DeleteProjectUseCase deleteProjectUseCase;

    @MockBean
    UserRepositoryPort userRepo;

    @MockBean
    SubscriptionRepositoryPort subscriptionRepo;

    @MockBean
    GetSlackWorkspaceSummaryUseCase getSlackWorkspaceSummaryUseCase;

    @MockBean
    GetDiscordConnectionSummaryUseCase getDiscordConnectionSummaryUseCase;

    @MockBean
    GetTelegramConnectionSummaryUseCase getTelegramConnectionSummaryUseCase;

    @MockBean
    RateLimitingConfig rateLimitingConfig;

    @Test
    void settingsPageExposesPlanSlackWorkspaceDiscordConnectionAndTelegramConnection() throws Exception {
        User user = buildUser("user-1", "user@example.com");
        Project project = project("proj-1", user);
        project.setSlackChannelId("C123");
        project.setSlackChannelName("private-incidents");
        project.setDiscordGuildId("G1");
        project.setDiscordGuildName("Errly Guild");
        project.setDiscordChannelId("D1");
        project.setDiscordChannelName("prod-errors");
        project.setTelegramChatId("chat-1");
        project.setTelegramChatTitle("Backend Alerts");
        project.setTelegramChatType("group");
        Subscription subscription = subscription(Plan.PRO, "user-1");

        when(userRepo.findByEmail("user@example.com")).thenReturn(Optional.of(user));
        when(listProjectsUseCase.execute(any())).thenReturn(new ListUserProjectsUseCase.Output(List.of(project)));
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(subscription));
        when(getSlackWorkspaceSummaryUseCase.execute(new GetSlackWorkspaceSummaryUseCase.Input("user@example.com")))
                .thenReturn(new GetSlackWorkspaceSummaryUseCase.Output("T1", "Errly Workspace"));
        when(getDiscordConnectionSummaryUseCase.execute(new GetDiscordConnectionSummaryUseCase.Input("user@example.com")))
                .thenReturn(new GetDiscordConnectionSummaryUseCase.Output("discord-user-1", "errly-dev"));
        when(getTelegramConnectionSummaryUseCase.execute(new GetTelegramConnectionSummaryUseCase.Input("user@example.com")))
                .thenReturn(new GetTelegramConnectionSummaryUseCase.Output("tg-1", "errly_user"));

        mockMvc.perform(get("/projects/proj-1/settings").with(user("user@example.com")))
                .andExpect(status().isOk())
                .andExpect(view().name("project/settings"))
                .andExpect(model().attribute("project", project))
                .andExpect(model().attribute("plan", Plan.PRO))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Project Checkout API settings")))
                .andExpect(model().attribute("slackWorkspace", new GetSlackWorkspaceSummaryUseCase.Output("T1", "Errly Workspace")))
                .andExpect(model().attribute("discordConnection", new GetDiscordConnectionSummaryUseCase.Output("discord-user-1", "errly-dev")))
                .andExpect(model().attribute("telegramConnection", new GetTelegramConnectionSummaryUseCase.Output("tg-1", "errly_user")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Save Slack settings")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Save Discord settings")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Save Telegram settings")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("slack-channel-fields")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Current Slack channel")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("private-incidents")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("id=\"slack-advanced-section\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("section-heading")))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("Save email settings"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("Email alerts"))))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("section-icon section-icon--slack")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("section-icon section-icon--discord")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("section-icon section-icon--telegram")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("appearance: none")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("transform: translateY(-1px)")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("box-shadow: 0 10px 24px rgba(0,0,0,0.22)")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("slackChannelFields.hidden = !shouldShow")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("slackChannelFields.style.display = shouldShow ? 'block' : 'none'")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("updateSlackAdvancedSectionVisibility()")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Discord alerts")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Telegram alerts")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("discord-channel-fields")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("telegram-destination-fields")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("id=\"telegram-advanced-section\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("telegramDestinationFields.hidden = !shouldShow")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("updateTelegramAdvancedSectionVisibility()")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Current Telegram destination")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Backend Alerts")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("telegram-destination-select")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("id=\"discord-advanced-section\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("discordChannelFields.hidden = !shouldShow")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("updateDiscordAdvancedSectionVisibility()")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Current Discord channel")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("prod-errors")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("discord-guild-select")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("discord-channel-select")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("discord-channel-error")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("id=\"slack-channel-error\" class=\"field-error\" hidden></div>\n                            <div class=\"field-help\">Type the channel name.")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("id=\"discord-channel-select\" class=\"integration-control\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("id=\"discord-channel-error\" class=\"field-error\" hidden></div>\n                            <div id=\"discord-bot-access-panel\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("integration-feedback integration-feedback--error")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("persistIntegrationToggle(")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("slackAlertsEnabled: enabled")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("discord-bot-access-panel")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Add Errly bot to this server")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("showDiscordChannelError(errorMessage)")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("showDiscordBotAccess(errorBody.message, errorBody.botInviteUrl)")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("clearDiscordBotAccess()")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Disconnect Telegram")));
    }

    @Test
    void settingsPageExposesProjectScopedConnectLinksWhenIntegrationsAreDisconnected() throws Exception {
        User user = buildUser("user-1", "user@example.com");
        Project project = project("proj-1", user);
        Subscription subscription = subscription(Plan.PRO, "user-1");

        when(userRepo.findByEmail("user@example.com")).thenReturn(Optional.of(user));
        when(listProjectsUseCase.execute(any())).thenReturn(new ListUserProjectsUseCase.Output(List.of(project)));
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(subscription));
        when(getSlackWorkspaceSummaryUseCase.execute(new GetSlackWorkspaceSummaryUseCase.Input("user@example.com")))
                .thenReturn(null);
        when(getDiscordConnectionSummaryUseCase.execute(new GetDiscordConnectionSummaryUseCase.Input("user@example.com")))
                .thenReturn(null);
        when(getTelegramConnectionSummaryUseCase.execute(new GetTelegramConnectionSummaryUseCase.Input("user@example.com")))
                .thenReturn(null);

        mockMvc.perform(get("/projects/proj-1/settings").with(user("user@example.com")))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("href=\"/slack/connect?projectId=proj-1\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("href=\"/discord/connect?projectId=proj-1\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("href=\"/telegram/connect?projectId=proj-1\"")));
    }

    @Test
    void settingsPageSavesEachAlertSectionIndependently() throws Exception {
        User user = buildUser("user-1", "user@example.com");
        Project project = project("proj-1", user);
        Subscription subscription = subscription(Plan.PRO, "user-1");

        when(userRepo.findByEmail("user@example.com")).thenReturn(Optional.of(user));
        when(listProjectsUseCase.execute(any())).thenReturn(new ListUserProjectsUseCase.Output(List.of(project)));
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(subscription));
        when(getSlackWorkspaceSummaryUseCase.execute(new GetSlackWorkspaceSummaryUseCase.Input("user@example.com")))
                .thenReturn(new GetSlackWorkspaceSummaryUseCase.Output("T1", "Errly Workspace"));
        when(getDiscordConnectionSummaryUseCase.execute(new GetDiscordConnectionSummaryUseCase.Input("user@example.com")))
                .thenReturn(new GetDiscordConnectionSummaryUseCase.Output("discord-user-1", "errly-dev"));
        when(getTelegramConnectionSummaryUseCase.execute(new GetTelegramConnectionSummaryUseCase.Input("user@example.com")))
                .thenReturn(new GetTelegramConnectionSummaryUseCase.Output("tg-1", "errly_user"));

        mockMvc.perform(get("/projects/proj-1/settings").with(user("user@example.com")))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("await saveSettings(collectSlackSettings(), 'slack');")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("await saveSettings(collectDiscordSettings(), 'discord');")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("await saveSettings(collectTelegramSettings(), 'telegram');")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("slackAlertsEnabled: enabled")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("discordAlertsEnabled: enabled")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("telegramAlertsEnabled: enabled")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("slack-text-input")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("telegramDestinationType: telegramDestinationType")))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("collectEmailSettings"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("...collectSlackSettings()"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("...collectDiscordSettings()"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("alert('Type a Slack channel before enabling Slack alerts.')"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("alert('The typed Slack channel does not exist in this workspace.')"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("alert('Select a Discord server before enabling Discord alerts.')"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("alert('Select a Discord channel before enabling Discord alerts.')"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("alert('Select a Telegram destination before enabling Telegram alerts.')"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("alert('Failed to disconnect Slack workspace.')"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("alert('Failed to disconnect Discord.')"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("alert('Failed to disconnect Telegram.')"))));
    }

    @Test
    void settingsPageShowsUpgradeCtasForFreePlanLockedFeatures() throws Exception {
        User user = buildUser("user-1", "user@example.com");
        Project project = project("proj-1", user);
        Subscription subscription = subscription(Plan.FREE, "user-1");

        when(userRepo.findByEmail("user@example.com")).thenReturn(Optional.of(user));
        when(listProjectsUseCase.execute(any())).thenReturn(new ListUserProjectsUseCase.Output(List.of(project)));
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(subscription));
        when(getSlackWorkspaceSummaryUseCase.execute(new GetSlackWorkspaceSummaryUseCase.Input("user@example.com")))
                .thenReturn(null);
        when(getDiscordConnectionSummaryUseCase.execute(new GetDiscordConnectionSummaryUseCase.Input("user@example.com")))
                .thenReturn(null);
        when(getTelegramConnectionSummaryUseCase.execute(new GetTelegramConnectionSummaryUseCase.Input("user@example.com")))
                .thenReturn(null);

        mockMvc.perform(get("/projects/proj-1/settings").with(user("user@example.com")))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("id=\"slack-alerts-toggle\" disabled=\"disabled\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("id=\"discord-alerts-toggle\" disabled=\"disabled\"")))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("id=\"telegram-alerts-toggle\" disabled=\"disabled\""))))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Upgrade to Pro to enable Slack alerts")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Upgrade to Pro to enable Discord alerts")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Free plan can send Telegram alerts only to direct messages")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Upgrade to errly Pro")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("class=\"locked-upgrade-cta\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("href=\"/upgrade\"")));
    }

    @Test
    void settingsPageHidesEmailUsageCardForFreePlan() throws Exception {
        User user = buildUser("user-1", "user@example.com");
        Project project = project("proj-1", user);
        Subscription subscription = subscription(Plan.FREE, "user-1");
        subscription.setEmailAlertCountCurrentPeriod(12);

        when(userRepo.findByEmail("user@example.com")).thenReturn(Optional.of(user));
        when(listProjectsUseCase.execute(any())).thenReturn(new ListUserProjectsUseCase.Output(List.of(project)));
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(subscription));
        when(getSlackWorkspaceSummaryUseCase.execute(new GetSlackWorkspaceSummaryUseCase.Input("user@example.com")))
                .thenReturn(null);
        when(getDiscordConnectionSummaryUseCase.execute(new GetDiscordConnectionSummaryUseCase.Input("user@example.com")))
                .thenReturn(null);
        when(getTelegramConnectionSummaryUseCase.execute(new GetTelegramConnectionSummaryUseCase.Input("user@example.com")))
                .thenReturn(null);

        mockMvc.perform(get("/projects/proj-1/settings").with(user("user@example.com")))
                .andExpect(status().isOk())
                .andExpect(model().attribute("subscription", subscription))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("emails sent this month"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("Email alerts"))));
    }

    @Test
    void settingsPageKeepsEmailUsageHiddenForFreeAndPro() throws Exception {
        User user = buildUser("user-1", "user@example.com");
        Project project = project("proj-1", user);
        Subscription freeSubscription = subscription(Plan.FREE, "user-1");
        freeSubscription.setEmailAlertCountCurrentPeriod(17);

        when(userRepo.findByEmail("user@example.com")).thenReturn(Optional.of(user));
        when(listProjectsUseCase.execute(any())).thenReturn(new ListUserProjectsUseCase.Output(List.of(project)));
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(freeSubscription));
        when(getSlackWorkspaceSummaryUseCase.execute(new GetSlackWorkspaceSummaryUseCase.Input("user@example.com")))
                .thenReturn(null);
        when(getDiscordConnectionSummaryUseCase.execute(new GetDiscordConnectionSummaryUseCase.Input("user@example.com")))
                .thenReturn(null);
        when(getTelegramConnectionSummaryUseCase.execute(new GetTelegramConnectionSummaryUseCase.Input("user@example.com")))
                .thenReturn(null);

        mockMvc.perform(get("/projects/proj-1/settings").with(user("user@example.com")))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("emails sent this month"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("Free plan: 17 / 20 emails sent this month"))));

        Subscription proSubscription = subscription(Plan.PRO, "user-1");
        proSubscription.setEmailAlertCountCurrentPeriod(12);

        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(proSubscription));
        when(getSlackWorkspaceSummaryUseCase.execute(new GetSlackWorkspaceSummaryUseCase.Input("user@example.com")))
                .thenReturn(new GetSlackWorkspaceSummaryUseCase.Output("T1", "Errly Workspace"));
        when(getDiscordConnectionSummaryUseCase.execute(new GetDiscordConnectionSummaryUseCase.Input("user@example.com")))
                .thenReturn(new GetDiscordConnectionSummaryUseCase.Output("discord-user-1", "errly-dev"));
        when(getTelegramConnectionSummaryUseCase.execute(new GetTelegramConnectionSummaryUseCase.Input("user@example.com")))
                .thenReturn(new GetTelegramConnectionSummaryUseCase.Output("tg-1", "errly_user"));

        mockMvc.perform(get("/projects/proj-1/settings").with(user("user@example.com")))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("emails sent this month"))));
    }

    @Test
    void settingsPageKeepsSlackAndDiscordTogglesEnabledForProPlan() throws Exception {
        User user = buildUser("user-1", "user@example.com");
        Project project = project("proj-1", user);
        Subscription subscription = subscription(Plan.PRO, "user-1");

        when(userRepo.findByEmail("user@example.com")).thenReturn(Optional.of(user));
        when(listProjectsUseCase.execute(any())).thenReturn(new ListUserProjectsUseCase.Output(List.of(project)));
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(subscription));
        when(getSlackWorkspaceSummaryUseCase.execute(new GetSlackWorkspaceSummaryUseCase.Input("user@example.com")))
                .thenReturn(new GetSlackWorkspaceSummaryUseCase.Output("T1", "Errly Workspace"));
        when(getDiscordConnectionSummaryUseCase.execute(new GetDiscordConnectionSummaryUseCase.Input("user@example.com")))
                .thenReturn(new GetDiscordConnectionSummaryUseCase.Output("discord-user-1", "errly-dev"));
        when(getTelegramConnectionSummaryUseCase.execute(new GetTelegramConnectionSummaryUseCase.Input("user@example.com")))
                .thenReturn(new GetTelegramConnectionSummaryUseCase.Output("tg-1", "errly_user"));

        mockMvc.perform(get("/projects/proj-1/settings").with(user("user@example.com")))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("id=\"slack-alerts-toggle\" disabled=\"disabled\""))))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("id=\"discord-alerts-toggle\" disabled=\"disabled\""))))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("Upgrade to Pro to enable Slack alerts"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("Upgrade to Pro to enable Discord alerts"))));
    }

    @Test
    void createProjectShowsPublishedDependencyCoordinatesForBoot2AndBoot3() throws Exception {
        User user = buildUser("user-1", "user@example.com");
        when(userRepo.findByEmail("user@example.com")).thenReturn(Optional.of(user));
        when(createProjectUseCase.execute(any())).thenReturn(new CreateProjectUseCase.Output("proj-1", "api-key-123"));

        mockMvc.perform(post("/projects")
                        .with(user("user@example.com"))
                        .param("name", "Checkout API"))
                .andExpect(status().isOk())
                .andExpect(view().name("project/created"))
                .andExpect(model().attribute("projectName", "Checkout API"))
                .andExpect(model().attribute("apiKey", "api-key-123"))
                .andExpect(model().attribute("errlyGroupId", "io.github.gms92"))
                .andExpect(model().attribute("errlyVersion", "0.1.1"))
                .andExpect(model().attribute("errlyErrorEndpoint", "http://178.105.37.170:8080/errors"))
                .andExpect(model().attribute("errlySpringBoot2Artifact", "errly-spring-boot2"))
                .andExpect(model().attribute("errlySpringBoot3Artifact", "errly-spring-boot3"))
                .andExpect(model().attribute("errlyCoreArtifact", "errly-core"))
                .andExpect(model().attribute("errlySpringBoot2Coordinate", "'io.github.gms92:errly-spring-boot2:0.1.1'"))
                .andExpect(model().attribute("errlySpringBoot3Coordinate", "'io.github.gms92:errly-spring-boot3:0.1.1'"))
                .andExpect(model().attribute("errlyCoreCoordinate", "'io.github.gms92:errly-core:0.1.1'"))
                .andExpect(model().attribute("errlySpringBoot2Gradle", "implementation 'io.github.gms92:errly-spring-boot2:0.1.1'"))
                .andExpect(model().attribute("errlySpringBoot3Gradle", "implementation 'io.github.gms92:errly-spring-boot3:0.1.1'"))
                .andExpect(model().attribute("errlyCoreGradle", "implementation 'io.github.gms92:errly-core:0.1.1'"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Choose the starter that matches your Spring Boot version.")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Spring Boot 2")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Spring Boot 3")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Plain Java")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("@EnableErrly")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("io.github.gms92")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("errly-spring-boot2")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("errly-spring-boot3")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("errly-core")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("ErrorSender</span> errly")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("ErrorPayload.from(ex)")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("setDefaultUncaughtExceptionHandler")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("0.1.1")));
    }

    @Test
    void createProjectReturnsNewPageWithErrorWhenPlanLimitIsReached() throws Exception {
        User user = buildUser("user-1", "user@example.com");
        when(userRepo.findByEmail("user@example.com")).thenReturn(Optional.of(user));
        when(createProjectUseCase.execute(any())).thenThrow(new IllegalStateException("Project limit reached for current plan"));

        mockMvc.perform(post("/projects")
                        .with(user("user@example.com"))
                        .param("name", "Checkout API"))
                .andExpect(status().isOk())
                .andExpect(view().name("project/new"))
                .andExpect(model().attribute("error", "Project limit reached for current plan"))
                .andExpect(model().attribute("projectName", "Checkout API"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Project limit reached for current plan")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Upgrade to errly Pro")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("class=\"upgrade-link\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("href=\"/upgrade\"")));
    }

    private User buildUser(String id, String email) {
        User user = new User();
        user.setEmail(email);
        try {
            var field = User.class.getDeclaredField("id");
            field.setAccessible(true);
            field.set(user, id);
            return user;
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private Project project(String id, User user) {
        Project project = new Project();
        project.setName("Checkout API");
        project.setUser(user);
        try {
            var field = Project.class.getDeclaredField("id");
            field.setAccessible(true);
            field.set(project, id);
            return project;
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private Subscription subscription(Plan plan, String userId) {
        Subscription subscription = new Subscription();
        subscription.setUserId(userId);
        subscription.setPlan(plan);
        subscription.setBillingAnchorDay(1);
        subscription.setCurrentPeriodStart(LocalDate.now());
        subscription.setCurrentPeriodEnd(LocalDate.now().plusMonths(1));
        return subscription;
    }
}

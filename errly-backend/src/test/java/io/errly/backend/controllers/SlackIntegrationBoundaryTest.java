package io.errly.backend.controllers;

import io.errly.backend.application.usecase.slack.BuildSlackInstallUrlUseCase;
import io.errly.backend.application.usecase.slack.DisconnectSlackWorkspaceUseCase;
import io.errly.backend.application.usecase.slack.GetSlackWorkspaceSummaryUseCase;
import io.errly.backend.application.usecase.slack.HandleSlackOAuthCallbackUseCase;
import io.errly.backend.application.usecase.slack.ListSlackChannelsUseCase;
import io.errly.backend.boundaries.SlackIntegrationBoundary;
import io.errly.backend.config.RateLimitingConfig;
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

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = SlackIntegrationBoundary.class, excludeAutoConfiguration = UserDetailsServiceAutoConfiguration.class)
@Import(SlackIntegrationBoundaryTest.TestSecurityConfig.class)
class SlackIntegrationBoundaryTest {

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
    BuildSlackInstallUrlUseCase buildSlackInstallUrlUseCase;

    @MockBean
    HandleSlackOAuthCallbackUseCase handleSlackOAuthCallbackUseCase;

    @MockBean
    ListSlackChannelsUseCase listSlackChannelsUseCase;

    @MockBean
    DisconnectSlackWorkspaceUseCase disconnectSlackWorkspaceUseCase;

    @MockBean
    GetSlackWorkspaceSummaryUseCase getSlackWorkspaceSummaryUseCase;

    @MockBean
    RateLimitingConfig rateLimitingConfig;

    @Test
    void redirectsToSlackInstallUrl() throws Exception {
        when(buildSlackInstallUrlUseCase.execute(any())).thenReturn(new BuildSlackInstallUrlUseCase.Output("https://slack.test/install"));

        mockMvc.perform(get("/slack/connect").param("projectId", "proj-1").with(user("user@example.com")))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", "https://slack.test/install"));
    }

    @Test
    void redirectsSlackCallbackBackToProjectSettings() throws Exception {
        mockMvc.perform(get("/slack/oauth/callback")
                        .param("code", "code-123")
                        .param("projectId", "proj-1")
                        .with(user("user@example.com")))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", "/projects/proj-1/settings"));

        verify(handleSlackOAuthCallbackUseCase).execute(new HandleSlackOAuthCallbackUseCase.Input("user@example.com", "code-123"));
    }

    @Test
    void redirectsSlackCallbackBackToProjectSettingsUsingSessionProjectId() throws Exception {
        mockMvc.perform(get("/slack/oauth/callback")
                        .param("code", "code-123")
                        .sessionAttr("ERRLY_SLACK_PROJECT_ID", "proj-1")
                        .with(user("user@example.com")))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", "/projects/proj-1/settings"));

        verify(handleSlackOAuthCallbackUseCase).execute(new HandleSlackOAuthCallbackUseCase.Input("user@example.com", "code-123"));
    }

    @Test
    void returnsWorkspaceSummary() throws Exception {
        when(getSlackWorkspaceSummaryUseCase.execute(any()))
                .thenReturn(new GetSlackWorkspaceSummaryUseCase.Output("T1", "Errly Workspace"));

        mockMvc.perform(get("/slack/workspace").with(user("user@example.com")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.teamId").value("T1"))
                .andExpect(jsonPath("$.teamName").value("Errly Workspace"));
    }

    @Test
    void returnsAvailableChannels() throws Exception {
        when(listSlackChannelsUseCase.execute(any())).thenReturn(new ListSlackChannelsUseCase.Output(List.of(
                new ListSlackChannelsUseCase.Channel("C1", "backend-alerts"),
                new ListSlackChannelsUseCase.Channel("C2", "prod-incidents")
        )));

        mockMvc.perform(get("/slack/channels").with(user("user@example.com")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("C1"))
                .andExpect(jsonPath("$[0].name").value("backend-alerts"))
                .andExpect(jsonPath("$[1].id").value("C2"));
    }

    @Test
    void disconnectsWorkspace() throws Exception {
        mockMvc.perform(delete("/slack/workspace").with(user("user@example.com")))
                .andExpect(status().isNoContent());

        verify(disconnectSlackWorkspaceUseCase).execute(new DisconnectSlackWorkspaceUseCase.Input("user@example.com"));
    }
}

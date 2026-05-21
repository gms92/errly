package io.errly.backend.controllers;

import io.errly.backend.application.usecase.discord.BuildDiscordInstallUrlUseCase;
import io.errly.backend.application.usecase.discord.BuildDiscordBotInviteUrlUseCase;
import io.errly.backend.application.usecase.discord.DisconnectDiscordConnectionUseCase;
import io.errly.backend.application.usecase.discord.GetDiscordConnectionSummaryUseCase;
import io.errly.backend.application.usecase.discord.HandleDiscordOAuthCallbackUseCase;
import io.errly.backend.application.usecase.discord.ListDiscordChannelsUseCase;
import io.errly.backend.application.usecase.discord.ListDiscordGuildsUseCase;
import io.errly.backend.boundaries.DiscordIntegrationBoundary;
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
import static org.mockito.ArgumentMatchers.eq;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = DiscordIntegrationBoundary.class, excludeAutoConfiguration = UserDetailsServiceAutoConfiguration.class)
@Import(DiscordIntegrationBoundaryTest.TestSecurityConfig.class)
class DiscordIntegrationBoundaryTest {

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
    BuildDiscordInstallUrlUseCase buildDiscordInstallUrlUseCase;

    @MockBean
    BuildDiscordBotInviteUrlUseCase buildDiscordBotInviteUrlUseCase;

    @MockBean
    HandleDiscordOAuthCallbackUseCase handleDiscordOAuthCallbackUseCase;

    @MockBean
    ListDiscordGuildsUseCase listDiscordGuildsUseCase;

    @MockBean
    ListDiscordChannelsUseCase listDiscordChannelsUseCase;

    @MockBean
    DisconnectDiscordConnectionUseCase disconnectDiscordConnectionUseCase;

    @MockBean
    GetDiscordConnectionSummaryUseCase getDiscordConnectionSummaryUseCase;

    @MockBean
    RateLimitingConfig rateLimitingConfig;

    @Test
    void redirectsToDiscordInstallUrl() throws Exception {
        when(buildDiscordInstallUrlUseCase.execute(any()))
                .thenReturn(new BuildDiscordInstallUrlUseCase.Output("https://discord.test/oauth2/authorize"));

        mockMvc.perform(get("/discord/connect").param("projectId", "proj-1").with(user("user@example.com")))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", "https://discord.test/oauth2/authorize"));
    }

    @Test
    void redirectsDiscordCallbackBackToProjectSettings() throws Exception {
        mockMvc.perform(get("/discord/oauth/callback")
                        .param("code", "code-123")
                        .param("projectId", "proj-1")
                        .with(user("user@example.com")))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", "/projects/proj-1/settings"));

        verify(handleDiscordOAuthCallbackUseCase).execute(new HandleDiscordOAuthCallbackUseCase.Input("user@example.com", "code-123"));
    }

    @Test
    void redirectsDiscordCallbackBackToProjectSettingsUsingSessionProjectId() throws Exception {
        mockMvc.perform(get("/discord/oauth/callback")
                        .param("code", "code-123")
                        .sessionAttr("ERRLY_DISCORD_PROJECT_ID", "proj-1")
                        .with(user("user@example.com")))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", "/projects/proj-1/settings"));

        verify(handleDiscordOAuthCallbackUseCase).execute(new HandleDiscordOAuthCallbackUseCase.Input("user@example.com", "code-123"));
    }

    @Test
    void returnsConnectionSummary() throws Exception {
        when(getDiscordConnectionSummaryUseCase.execute(any()))
                .thenReturn(new GetDiscordConnectionSummaryUseCase.Output("discord-user-1", "errly-dev"));

        mockMvc.perform(get("/discord/connection").with(user("user@example.com")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.discordUserId").value("discord-user-1"))
                .andExpect(jsonPath("$.username").value("errly-dev"));
    }

    @Test
    void returnsAvailableGuilds() throws Exception {
        when(listDiscordGuildsUseCase.execute(any())).thenReturn(new ListDiscordGuildsUseCase.Output(List.of(
                new ListDiscordGuildsUseCase.Guild("G1", "Errly Guild"),
                new ListDiscordGuildsUseCase.Guild("G2", "Ops Guild")
        )));

        mockMvc.perform(get("/discord/guilds").with(user("user@example.com")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("G1"))
                .andExpect(jsonPath("$[0].name").value("Errly Guild"))
                .andExpect(jsonPath("$[1].id").value("G2"));
    }

    @Test
    void returnsAvailableChannelsForGuild() throws Exception {
        when(listDiscordChannelsUseCase.execute(any())).thenReturn(new ListDiscordChannelsUseCase.Output(List.of(
                new ListDiscordChannelsUseCase.Channel("D1", "prod-errors"),
                new ListDiscordChannelsUseCase.Channel("D2", "dev-errors")
        )));

        mockMvc.perform(get("/discord/channels").param("guildId", "G1").with(user("user@example.com")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("D1"))
                .andExpect(jsonPath("$[0].name").value("prod-errors"));
    }

    @Test
    void returnsBotInviteWhenChannelListingNeedsServerAuthorization() throws Exception {
        when(listDiscordChannelsUseCase.execute(any()))
                .thenThrow(new IllegalStateException("Discord bot does not have access to this server yet. Add the Errly bot to the selected server and try again."));
        when(buildDiscordBotInviteUrlUseCase.execute(eq(new BuildDiscordBotInviteUrlUseCase.Input("user@example.com", "G1"))))
                .thenReturn(new BuildDiscordBotInviteUrlUseCase.Output("https://discord.test/oauth2/authorize?guild_id=G1"));

        mockMvc.perform(get("/discord/channels").param("guildId", "G1").with(user("user@example.com")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Discord bot does not have access to this server yet. Add the Errly bot to the selected server and try again."))
                .andExpect(jsonPath("$.botInviteUrl").value("https://discord.test/oauth2/authorize?guild_id=G1"));
    }

    @Test
    void redirectsToDiscordBotInviteUrl() throws Exception {
        when(buildDiscordBotInviteUrlUseCase.execute(eq(new BuildDiscordBotInviteUrlUseCase.Input("user@example.com", "G1"))))
                .thenReturn(new BuildDiscordBotInviteUrlUseCase.Output("https://discord.test/oauth2/authorize?guild_id=G1"));

        mockMvc.perform(get("/discord/bot/invite").param("guildId", "G1").with(user("user@example.com")))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", "https://discord.test/oauth2/authorize?guild_id=G1"));
    }

    @Test
    void disconnectsDiscordConnection() throws Exception {
        mockMvc.perform(delete("/discord/connection").with(user("user@example.com")))
                .andExpect(status().isNoContent());

        verify(disconnectDiscordConnectionUseCase).execute(new DisconnectDiscordConnectionUseCase.Input("user@example.com"));
    }
}

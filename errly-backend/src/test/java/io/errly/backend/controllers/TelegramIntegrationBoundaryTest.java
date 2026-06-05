package io.errly.backend.controllers;

import io.errly.backend.application.usecase.telegram.ConnectTelegramUseCase;
import io.errly.backend.application.usecase.telegram.DisconnectTelegramConnectionUseCase;
import io.errly.backend.application.usecase.telegram.GetTelegramConnectionSummaryUseCase;
import io.errly.backend.application.usecase.telegram.ListTelegramDestinationsUseCase;
import io.errly.backend.boundaries.TelegramIntegrationBoundary;
import io.errly.backend.config.RateLimitingConfig;
import io.errly.backend.domain.User;
import io.errly.backend.domain.port.UserRepositoryPort;
import io.errly.backend.infrastructure.telegram.TelegramProperties;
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
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = TelegramIntegrationBoundary.class, excludeAutoConfiguration = UserDetailsServiceAutoConfiguration.class)
@Import(TelegramIntegrationBoundaryTest.TestSecurityConfig.class)
class TelegramIntegrationBoundaryTest {

    @TestConfiguration
    @EnableWebSecurity
    static class TestSecurityConfig {
        @Bean
        SecurityFilterChain testFilterChain(HttpSecurity http) throws Exception {
            http.csrf(csrf -> csrf.disable())
                    .authorizeHttpRequests(auth -> auth.anyRequest().permitAll());
            return http.build();
        }

        @Bean
        TelegramProperties telegramProperties() {
            return new TelegramProperties(true, "bot-token", "errly_bot", "https://telegram.test");
        }
    }

    @Autowired
    MockMvc mockMvc;

    @MockBean
    ConnectTelegramUseCase connectTelegramUseCase;

    @MockBean
    DisconnectTelegramConnectionUseCase disconnectTelegramConnectionUseCase;

    @MockBean
    GetTelegramConnectionSummaryUseCase getTelegramConnectionSummaryUseCase;

    @MockBean
    ListTelegramDestinationsUseCase listTelegramDestinationsUseCase;

    @MockBean
    UserRepositoryPort userRepositoryPort;

    @MockBean
    RateLimitingConfig rateLimitingConfig;

    @Test
    void returnsConnectionSummary() throws Exception {
        when(getTelegramConnectionSummaryUseCase.execute(any()))
                .thenReturn(new GetTelegramConnectionSummaryUseCase.Output("tg-1", "errly_user"));

        mockMvc.perform(get("/telegram/connection").with(user("user@example.com")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.telegramUserId").value("tg-1"))
                .andExpect(jsonPath("$.telegramUsername").value("errly_user"));
    }

    @Test
    void redirectsToTelegramBotUsername() throws Exception {
        when(userRepositoryPort.findByEmail("user@example.com")).thenReturn(java.util.Optional.of(buildDomainUser("user-1")));
        mockMvc.perform(get("/telegram/connect").param("projectId", "proj-1").with(user("user@example.com")))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", "https://t.me/errly_bot?start=errly-connect-user-1"));
    }

    @Test
    void returnsNotFoundWhenConnectionSummaryIsMissing() throws Exception {
        when(getTelegramConnectionSummaryUseCase.execute(any())).thenReturn(null);

        mockMvc.perform(get("/telegram/connection").with(user("user@example.com")))
                .andExpect(status().isNotFound());
    }

    @Test
    void returnsAvailableDestinations() throws Exception {
        when(listTelegramDestinationsUseCase.execute(any())).thenReturn(new ListTelegramDestinationsUseCase.Output(List.of(
                new ListTelegramDestinationsUseCase.Destination("chat-1", "Backend Alerts", "group"),
                new ListTelegramDestinationsUseCase.Destination("chat-2", "SRE Direct", "private")
        )));

        mockMvc.perform(get("/telegram/destinations").with(user("user@example.com")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("chat-1"))
                .andExpect(jsonPath("$[0].title").value("Backend Alerts"))
                .andExpect(jsonPath("$[0].type").value("group"));
    }

    @Test
    void connectsTelegramAccount() throws Exception {
        mockMvc.perform(post("/telegram/connect")
                        .with(user("user@example.com"))
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {
                                  "telegramUserId": "tg-1",
                                  "telegramUsername": "errly_user"
                                }
                                """))
                .andExpect(status().isNoContent());

        verify(connectTelegramUseCase).execute(new ConnectTelegramUseCase.Input("user@example.com", "tg-1", "errly_user"));
    }

    @Test
    void disconnectsTelegramConnection() throws Exception {
        mockMvc.perform(delete("/telegram/connection").with(user("user@example.com")))
                .andExpect(status().isNoContent());

        verify(disconnectTelegramConnectionUseCase)
                .execute(new DisconnectTelegramConnectionUseCase.Input("user@example.com"));
    }

    @Test
    void rejectsTelegramRequestsWhenIntegrationIsDisabled() throws Exception {
        ConnectTelegramUseCase connectUseCase = mock(ConnectTelegramUseCase.class);
        DisconnectTelegramConnectionUseCase disconnectUseCase = mock(DisconnectTelegramConnectionUseCase.class);
        GetTelegramConnectionSummaryUseCase summaryUseCase = mock(GetTelegramConnectionSummaryUseCase.class);
        ListTelegramDestinationsUseCase destinationsUseCase = mock(ListTelegramDestinationsUseCase.class);
        TelegramIntegrationBoundary boundary = new TelegramIntegrationBoundary(
                new TelegramProperties(false, "bot-token", "errly_bot", "https://telegram.test"),
                userRepositoryPort,
                connectUseCase,
                disconnectUseCase,
                summaryUseCase,
                destinationsUseCase
        );
        MockMvc disabledMockMvc = MockMvcBuilders.standaloneSetup(boundary).build();

        disabledMockMvc.perform(get("/telegram/destinations").principal(() -> "user@example.com"))
                .andExpect(status().isServiceUnavailable());

        verifyNoInteractions(destinationsUseCase);
    }

    @Test
    void redirectsBackWhenTelegramBotUsernameIsMissing() throws Exception {
        TelegramIntegrationBoundary boundary = new TelegramIntegrationBoundary(
                new TelegramProperties(true, "bot-token", null, "https://telegram.test"),
                userRepositoryPort,
                connectTelegramUseCase,
                disconnectTelegramConnectionUseCase,
                getTelegramConnectionSummaryUseCase,
                listTelegramDestinationsUseCase
        );
        MockMvc customMockMvc = MockMvcBuilders.standaloneSetup(boundary).build();

        customMockMvc.perform(get("/telegram/connect").param("projectId", "proj-1").principal(() -> "user@example.com"))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", "/projects/proj-1/settings?telegram_connect_unavailable"));
    }

    private User buildDomainUser(String id) {
        User user = new User();
        user.setEmail("user@example.com");
        try {
            var field = User.class.getDeclaredField("id");
            field.setAccessible(true);
            field.set(user, id);
            return user;
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}

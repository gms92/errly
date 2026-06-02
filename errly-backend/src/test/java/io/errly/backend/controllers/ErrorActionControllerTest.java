package io.errly.backend.controllers;

import io.errly.backend.application.usecase.dashboard.GetDashboardUseCase;
import io.errly.backend.application.usecase.dashboard.GetErrorDetailUseCase;
import io.errly.backend.application.usecase.dashboard.GetTrackedMethodDetailUseCase;
import io.errly.backend.application.usecase.errorrule.IgnoreErrorUseCase;
import io.errly.backend.application.usecase.metrics.GetMetricsUseCase;
import io.errly.backend.application.usecase.errorrule.ReopenIgnoredErrorUseCase;
import io.errly.backend.application.usecase.errorrule.ResolveErrorUseCase;
import io.errly.backend.domain.User;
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
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Optional;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = DashboardController.class, excludeAutoConfiguration = UserDetailsServiceAutoConfiguration.class)
@Import(ErrorActionControllerTest.TestSecurityConfig.class)
class ErrorActionControllerTest {

    @TestConfiguration
    @EnableWebSecurity
    static class TestSecurityConfig {
        @Bean
        SecurityFilterChain testFilterChain(HttpSecurity http) throws Exception {
            http.csrf(csrf -> csrf.disable())
                .authorizeHttpRequests(auth -> auth.anyRequest().authenticated());
            return http.build();
        }
    }

    @Autowired
    MockMvc mockMvc;

    @MockBean
    GetDashboardUseCase getDashboardUseCase;

    @MockBean
    GetErrorDetailUseCase getErrorDetailUseCase;

    @MockBean
    GetTrackedMethodDetailUseCase getTrackedMethodDetailUseCase;

    @MockBean
    GetMetricsUseCase getMetricsUseCase;

    @MockBean
    UserRepositoryPort userRepo;

    @MockBean
    io.errly.backend.domain.port.SubscriptionRepositoryPort subscriptionRepo;

    @MockBean
    IgnoreErrorUseCase ignoreErrorUseCase;

    @MockBean
    ReopenIgnoredErrorUseCase reopenIgnoredErrorUseCase;

    @MockBean
    ResolveErrorUseCase resolveErrorUseCase;

    @MockBean
    io.errly.backend.config.RateLimitingConfig rateLimitingConfig;

    private User buildUserWithId(String id) throws Exception {
        User user = new User();
        var field = User.class.getDeclaredField("id");
        field.setAccessible(true);
        field.set(user, id);
        return user;
    }

    @Test
    @WithMockUser(username = "user@example.com")
    void ignoreEndpoint_callsIgnoreUseCaseAndRedirects() throws Exception {
        User user = buildUserWithId("user-1");
        when(userRepo.findByEmail("user@example.com")).thenReturn(Optional.of(user));

        mockMvc.perform(post("/errors/err-42/ignore"))
            .andExpect(status().is3xxRedirection())
            .andExpect(redirectedUrl("/dashboard"));

        verify(ignoreErrorUseCase).execute(new IgnoreErrorUseCase.Input("err-42", "user-1"));
    }

    @Test
    @WithMockUser(username = "user@example.com")
    void resolveEndpoint_callsResolveUseCaseAndRedirects() throws Exception {
        User user = buildUserWithId("user-1");
        when(userRepo.findByEmail("user@example.com")).thenReturn(Optional.of(user));

        mockMvc.perform(post("/errors/err-42/resolve"))
            .andExpect(status().is3xxRedirection())
            .andExpect(redirectedUrl("/dashboard"));

        verify(resolveErrorUseCase).execute(new ResolveErrorUseCase.Input("err-42", "user-1"));
    }

    @Test
    @WithMockUser(username = "user@example.com")
    void reopenEndpoint_callsReopenUseCaseAndRedirects() throws Exception {
        User user = buildUserWithId("user-1");
        when(userRepo.findByEmail("user@example.com")).thenReturn(Optional.of(user));

        mockMvc.perform(post("/errors/err-42/reopen"))
            .andExpect(status().is3xxRedirection())
            .andExpect(redirectedUrl("/dashboard"));

        verify(reopenIgnoredErrorUseCase).execute(new ReopenIgnoredErrorUseCase.Input("err-42", "user-1"));
    }
}

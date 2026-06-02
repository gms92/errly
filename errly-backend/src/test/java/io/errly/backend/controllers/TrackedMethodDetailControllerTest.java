package io.errly.backend.controllers;

import io.errly.backend.application.usecase.dashboard.GetDashboardUseCase;
import io.errly.backend.application.usecase.dashboard.GetErrorDetailUseCase;
import io.errly.backend.application.usecase.dashboard.GetTrackedMethodDetailUseCase;
import io.errly.backend.application.usecase.errorrule.IgnoreErrorUseCase;
import io.errly.backend.application.usecase.metrics.GetMetricsUseCase;
import io.errly.backend.application.usecase.errorrule.ReopenIgnoredErrorUseCase;
import io.errly.backend.application.usecase.errorrule.ResolveErrorUseCase;
import io.errly.backend.domain.TrackedMethodDocument;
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

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@WebMvcTest(controllers = DashboardController.class, excludeAutoConfiguration = UserDetailsServiceAutoConfiguration.class)
@Import(TrackedMethodDetailControllerTest.TestSecurityConfig.class)
class TrackedMethodDetailControllerTest {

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
    void trackedMethodDetailRendersTemplateWhenOwned() throws Exception {
        User user = buildUserWithId("user-1");
        TrackedMethodDocument trackedMethod = new TrackedMethodDocument();
        trackedMethod.setId("tm-1");
        trackedMethod.setGroup("billing");
        trackedMethod.setClassName("com.example.BillingService");
        trackedMethod.setMethodName("calculateTotal");
        trackedMethod.setExecutionCount(40L);
        trackedMethod.setErrorCount(4L);
        trackedMethod.setTotalDurationMs(1200L);
        trackedMethod.setMinDurationMs(5L);
        trackedMethod.setMaxDurationMs(80L);

        when(userRepo.findByEmail("user@example.com")).thenReturn(Optional.of(user));
        when(getTrackedMethodDetailUseCase.execute(any()))
                .thenReturn(new GetTrackedMethodDetailUseCase.Output(trackedMethod));

        mockMvc.perform(get("/tracked-methods/tm-1"))
                .andExpect(status().isOk())
                .andExpect(view().name("tracked-method-detail"))
                .andExpect(model().attribute("trackedMethod", trackedMethod))
                .andExpect(content().string(containsString("calculateTotal")))
                .andExpect(content().string(containsString("billing")))
                .andExpect(content().string(containsString("1200 ms")));
    }

    @Test
    @WithMockUser(username = "user@example.com")
    void trackedMethodDetailRedirectsWhenNotFoundOrUnauthorized() throws Exception {
        User user = buildUserWithId("user-1");

        when(userRepo.findByEmail("user@example.com")).thenReturn(Optional.of(user));
        when(getTrackedMethodDetailUseCase.execute(any()))
                .thenReturn(new GetTrackedMethodDetailUseCase.Output(null));

        mockMvc.perform(get("/tracked-methods/tm-404"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/dashboard"));
    }
}

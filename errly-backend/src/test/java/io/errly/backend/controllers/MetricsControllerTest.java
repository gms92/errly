package io.errly.backend.controllers;

import io.errly.backend.application.usecase.dashboard.GetDashboardUseCase;
import io.errly.backend.application.usecase.dashboard.GetErrorDetailUseCase;
import io.errly.backend.application.usecase.dashboard.GetTrackedMethodDetailUseCase;
import io.errly.backend.application.usecase.errorrule.IgnoreErrorUseCase;
import io.errly.backend.application.usecase.errorrule.ReopenIgnoredErrorUseCase;
import io.errly.backend.application.usecase.errorrule.ResolveErrorUseCase;
import io.errly.backend.application.usecase.metrics.GetMetricsUseCase;
import io.errly.backend.config.RateLimitingConfig;
import io.errly.backend.domain.Plan;
import io.errly.backend.domain.Project;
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
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@WebMvcTest(controllers = DashboardController.class, excludeAutoConfiguration = UserDetailsServiceAutoConfiguration.class)
@Import(MetricsControllerTest.TestSecurityConfig.class)
class MetricsControllerTest {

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
    GetDashboardUseCase getDashboardUseCase;

    @MockBean
    GetMetricsUseCase getMetricsUseCase;

    @MockBean
    GetErrorDetailUseCase getErrorDetailUseCase;

    @MockBean
    GetTrackedMethodDetailUseCase getTrackedMethodDetailUseCase;

    @MockBean
    io.errly.backend.domain.port.UserRepositoryPort userRepo;

    @MockBean
    io.errly.backend.domain.port.SubscriptionRepositoryPort subscriptionRepo;

    @MockBean
    IgnoreErrorUseCase ignoreErrorUseCase;

    @MockBean
    ReopenIgnoredErrorUseCase reopenIgnoredErrorUseCase;

    @MockBean
    ResolveErrorUseCase resolveErrorUseCase;

    @MockBean
    RateLimitingConfig rateLimitingConfig;

    @Test
    void metricsPageRendersProAccountMetricsAndSelectedProject() throws Exception {
        when(getMetricsUseCase.execute(any())).thenReturn(proMetricsOutput());

        mockMvc.perform(get("/metrics").param("projectId", "all").with(user("user@example.com")))
                .andExpect(status().isOk())
                .andExpect(view().name("metrics"))
                .andExpect(model().attributeExists("metrics"))
                .andExpect(content().string(containsString("errly Metrics")))
                .andExpect(content().string(containsString("All projects")))
                .andExpect(content().string(containsString("id=\"category-filter\"")))
                .andExpect(content().string(containsString("Resolved errors")))
                .andExpect(content().string(containsString("Projects")))
                .andExpect(content().string(containsString("Categories")))
                .andExpect(content().string(containsString("data-window=\"7\"")));
    }

    @Test
    void metricsPageRendersFreeSingleProjectViewWithoutAllProjectsControls() throws Exception {
        when(getMetricsUseCase.execute(any())).thenReturn(freeMetricsOutput());

        mockMvc.perform(get("/metrics").with(user("user@example.com")))
                .andExpect(status().isOk())
                .andExpect(view().name("metrics"))
                .andExpect(content().string(containsString("errly Metrics")))
                .andExpect(content().string(not(containsString("All projects"))))
                .andExpect(content().string(not(containsString("Projects with errors"))))
                .andExpect(content().string(not(containsString("id=\"category-filter\""))));
    }

    private GetMetricsUseCase.Output proMetricsOutput() {
        Project checkout = project("proj-1", "Checkout API");
        return new GetMetricsUseCase.Output(
                Plan.PRO,
                true,
                true,
                List.of(checkout),
                "all",
                "All projects",
                new GetMetricsUseCase.Summary(12, 30, 1, 1, 1, 2),
                java.util.Map.of("External Dependency Error", new GetMetricsUseCase.Summary(12, 30, 1, 1, 1, 2)),
                List.of("External Dependency Error"),
                List.of(new GetMetricsUseCase.TrendPoint("2026-06-01", 5, 1, java.util.Map.of("External Dependency Error", 5L), java.util.Map.of("External Dependency Error", 1L))),
                List.of(new GetMetricsUseCase.TopErrorGroup("err-1", "Timeout contacting gateway", 12, "2026-06-01 14:00 UTC", "External Dependency Error", true, false)),
                List.of(new GetMetricsUseCase.ProjectHealthRow("proj-1", "Checkout API", 12, "Timeout contacting gateway", 12, "2026-06-01 14:00 UTC"))
        );
    }

    private GetMetricsUseCase.Output freeMetricsOutput() {
        Project checkout = project("proj-1", "Checkout API");
        return new GetMetricsUseCase.Output(
                Plan.FREE,
                false,
                false,
                List.of(checkout),
                "proj-1",
                "Checkout API",
                new GetMetricsUseCase.Summary(12, 30, 0, 0, 1, 2),
                java.util.Map.of(),
                List.of(),
                List.of(new GetMetricsUseCase.TrendPoint("2026-06-01", 5, 0, java.util.Map.of(), java.util.Map.of())),
                List.of(new GetMetricsUseCase.TopErrorGroup("err-1", "Timeout contacting gateway", 12, "2026-06-01 14:00 UTC", "External Dependency Error", true, false)),
                List.of()
        );
    }

    private Project project(String id, String name) {
        Project project = new Project();
        ReflectionTestUtils.setField(project, "id", id);
        project.setName(name);
        return project;
    }
}

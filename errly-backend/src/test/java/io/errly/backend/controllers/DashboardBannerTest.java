package io.errly.backend.controllers;

import io.errly.backend.application.usecase.dashboard.GetDashboardUseCase;
import io.errly.backend.application.usecase.dashboard.GetErrorDetailUseCase;
import io.errly.backend.application.usecase.dashboard.GetTrackedMethodDetailUseCase;
import io.errly.backend.application.usecase.errorrule.IgnoreErrorUseCase;
import io.errly.backend.application.usecase.errorrule.ResolveErrorUseCase;
import io.errly.backend.domain.Plan;
import io.errly.backend.domain.Subscription;
import io.errly.backend.domain.SubscriptionStatus;
import io.errly.backend.domain.TrackedMethodDocument;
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

import java.time.LocalDate;
import java.util.Collections;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = DashboardController.class, excludeAutoConfiguration = UserDetailsServiceAutoConfiguration.class)
@Import(DashboardBannerTest.TestSecurityConfig.class)
class DashboardBannerTest {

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
    io.errly.backend.domain.port.UserRepositoryPort userRepo;

    @MockBean
    IgnoreErrorUseCase ignoreErrorUseCase;

    @MockBean
    ResolveErrorUseCase resolveErrorUseCase;

    @MockBean
    io.errly.backend.config.RateLimitingConfig rateLimitingConfig;

    private Subscription buildSubscription(Plan plan, long errorCount) {
        Subscription sub = new Subscription();
        sub.setUserId("user-1");
        sub.setPlan(plan);
        sub.setStatus(SubscriptionStatus.ACTIVE);
        sub.setBillingAnchorDay(1);
        sub.setCurrentPeriodStart(LocalDate.now().withDayOfMonth(1));
        sub.setCurrentPeriodEnd(LocalDate.now().plusMonths(1).withDayOfMonth(1));
        sub.setErrorCountCurrentPeriod(errorCount);
        sub.setWarningEmailSent(false);
        sub.setLimitEmailSent(false);
        return sub;
    }

    @Test
    @WithMockUser(username = "user@example.com")
    void showsRedBannerAt100Percent() throws Exception {
        Subscription sub = buildSubscription(Plan.FREE, 5000L);
        when(getDashboardUseCase.execute(any())).thenReturn(
            new GetDashboardUseCase.Output(sub, 5000L, 100, Collections.emptyList(), Collections.emptyList(), Collections.emptyList(), null)
        );

        mockMvc.perform(get("/dashboard"))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("Monthly error limit reached")));
    }

    @Test
    @WithMockUser(username = "user@example.com")
    void showsYellowBannerAt80Percent() throws Exception {
        Subscription sub = buildSubscription(Plan.FREE, 4000L);
        when(getDashboardUseCase.execute(any())).thenReturn(
            new GetDashboardUseCase.Output(sub, 5000L, 80, Collections.emptyList(), Collections.emptyList(), Collections.emptyList(), null)
        );

        mockMvc.perform(get("/dashboard"))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("You've used")));
    }

    @Test
    @WithMockUser(username = "user@example.com")
    void noLimitBannerForBusiness() throws Exception {
        Subscription sub = buildSubscription(Plan.BUSINESS, 999999L);
        when(getDashboardUseCase.execute(any())).thenReturn(
            new GetDashboardUseCase.Output(sub, Long.MAX_VALUE, 0, Collections.emptyList(), Collections.emptyList(), Collections.emptyList(), null)
        );

        mockMvc.perform(get("/dashboard"))
            .andExpect(status().isOk())
            .andExpect(content().string(not(containsString("Monthly error limit reached"))))
            .andExpect(content().string(not(containsString("You've used"))));
    }

    @Test
    @WithMockUser(username = "user@example.com")
    void rendersTrackedMethodCardsOnDashboard() throws Exception {
        Subscription sub = buildSubscription(Plan.FREE, 123L);
        TrackedMethodDocument trackedMethod = new TrackedMethodDocument();
        trackedMethod.setId("tm-1");
        trackedMethod.setMethodName("calculateTotal");
        trackedMethod.setGroup("billing");
        trackedMethod.setClassName("com.example.BillingService");
        trackedMethod.setExecutionCount(40L);
        trackedMethod.setErrorCount(4L);
        trackedMethod.setTotalDurationMs(1200L);
        trackedMethod.setMinDurationMs(5L);
        trackedMethod.setMaxDurationMs(80L);

        when(getDashboardUseCase.execute(any())).thenReturn(
            new GetDashboardUseCase.Output(
                sub,
                5000L,
                12,
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.singletonList(trackedMethod),
                "proj1"
            )
        );

        mockMvc.perform(get("/dashboard"))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("Tracked methods")))
            .andExpect(content().string(containsString("calculateTotal")))
            .andExpect(content().string(containsString("billing")))
            .andExpect(content().string(containsString("/tracked-methods/tm-1")));
    }
}

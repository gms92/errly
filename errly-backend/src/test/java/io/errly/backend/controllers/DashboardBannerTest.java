package io.errly.backend.controllers;

import io.errly.backend.application.usecase.dashboard.GetDashboardUseCase;
import io.errly.backend.application.usecase.dashboard.GetErrorDetailUseCase;
import io.errly.backend.application.usecase.dashboard.GetTrackedMethodDetailUseCase;
import io.errly.backend.application.usecase.errorrule.IgnoreErrorUseCase;
import io.errly.backend.application.usecase.errorrule.ResolveErrorUseCase;
import io.errly.backend.domain.ErrorAnalysisStatus;
import io.errly.backend.domain.ErrorDocument;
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

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = DashboardController.class, excludeAutoConfiguration = UserDetailsServiceAutoConfiguration.class)
@Import(DashboardBannerTest.TestSecurityConfig.class)
class DashboardBannerTest {

    private static final String STRUCTURED_CATEGORY = "Backend Bug";
    private static final String STRUCTURED_EXPLANATION = "This error is a null dereference during charge execution because a required dependency is not initialized before the request reaches the billing service.";
    private static final String STRUCTURED_PROMPT = "Inspect BillingService.charge, identify which dependency is null at line 42, trace the request setup for missing initialization, and add validation or initialization before invoking the charge flow.";
    private static final String LEGACY_ANALYSIS = "Legacy free-text analysis.";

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

    private ErrorDocument dashboardError() {
        ErrorDocument error = new ErrorDocument();
        error.setId("err-1");
        error.setExceptionClass("java.lang.NullPointerException");
        error.setMessage("Cannot invoke service");
        error.setTopClass("com.example.billing.BillingService");
        error.setTopMethod("charge");
        error.setTopLine(42);
        error.setCount(7);
        error.setLastSeenAt(Instant.parse("2026-04-29T12:00:00Z"));
        error.setRecentHits(3);
        error.setRequest(Map.of("endpoint", "/api/charges", "httpMethod", "POST"));
        return error;
    }

    @Test
    @WithMockUser(username = "user@example.com")
    void showsRedBannerAt100Percent() throws Exception {
        Subscription sub = buildSubscription(Plan.FREE, 5000L);
        when(getDashboardUseCase.execute(any())).thenReturn(
            new GetDashboardUseCase.Output(
                sub,
                5000L,
                100,
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                null
            )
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
            new GetDashboardUseCase.Output(
                sub,
                5000L,
                80,
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                null
            )
        );

        mockMvc.perform(get("/dashboard"))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("You've used")));
    }

    @Test
    @WithMockUser(username = "user@example.com")
    void showsUpgradeNavigationAndFreePlanMarketingBanner() throws Exception {
        Subscription sub = buildSubscription(Plan.FREE, 123L);
        when(getDashboardUseCase.execute(any())).thenReturn(
                new GetDashboardUseCase.Output(
                        sub,
                        5000L,
                        12,
                        Collections.emptyList(),
                        Collections.emptyList(),
                        Collections.emptyList(),
                        Collections.emptyList(),
                        Collections.emptyList(),
                        null
                )
        );

        mockMvc.perform(get("/dashboard"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(">Upgrade to errly Pro<")))
                .andExpect(content().string(containsString("href=\"/upgrade\"")));
    }

    @Test
    @WithMockUser(username = "user@example.com")
    void doesNotRenderTrackedMethodsOnDashboard() throws Exception {
        Subscription sub = buildSubscription(Plan.FREE, 123L);
        TrackedMethodDocument trackedMethod = new TrackedMethodDocument();
        trackedMethod.setId("tm-1");
        trackedMethod.setMethodName("calculateTotal");
        trackedMethod.setClassName("com.example.BillingService");

        when(getDashboardUseCase.execute(any())).thenReturn(
            new GetDashboardUseCase.Output(
                sub,
                5000L,
                12,
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.singletonList(trackedMethod),
                "proj1"
            )
        );

        mockMvc.perform(get("/dashboard"))
            .andExpect(status().isOk())
            .andExpect(content().string(not(containsString("Tracked methods"))))
            .andExpect(content().string(not(containsString("/tracked-methods/"))));
    }

    @Test
    @WithMockUser(username = "user@example.com")
    void rendersStructuredAiAnalysisInsideDashboardErrorCard() throws Exception {
        Subscription sub = buildSubscription(Plan.FREE, 123L);
        ErrorDocument error = dashboardError();
        error.setAnalysisStatus(ErrorAnalysisStatus.COMPLETED);
        error.setAnalysisCategory(STRUCTURED_CATEGORY);
        error.setAnalysisExplanation(STRUCTURED_EXPLANATION);
        error.setAnalysisInvestigationPrompt(STRUCTURED_PROMPT);

        when(getDashboardUseCase.execute(any())).thenReturn(
            new GetDashboardUseCase.Output(
                sub,
                5000L,
                12,
                Collections.emptyList(),
                List.of(error),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                "proj-1"
            )
        );

        mockMvc.perform(get("/dashboard").with(csrf()))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString(STRUCTURED_CATEGORY)))
            .andExpect(content().string(containsString(STRUCTURED_EXPLANATION)))
            .andExpect(content().string(containsString(STRUCTURED_PROMPT)))
            .andExpect(content().string(containsString("toggleAiPanel(this)")))
            .andExpect(content().string(not(containsString(LEGACY_ANALYSIS))))
            .andExpect(content().string(not(containsString("Analysis unavailable."))))
            .andExpect(content().string(containsString("data-ai-expandable=\"explanation\"")))
            .andExpect(content().string(containsString("data-ai-expandable=\"prompt\"")));
    }

    @Test
    @WithMockUser(username = "user@example.com")
    void rendersLegacyAiAnalysisFallbackOnDashboard() throws Exception {
        Subscription sub = buildSubscription(Plan.FREE, 123L);
        ErrorDocument error = dashboardError();
        error.setAnalysis(LEGACY_ANALYSIS);

        when(getDashboardUseCase.execute(any())).thenReturn(
            new GetDashboardUseCase.Output(
                sub,
                5000L,
                12,
                Collections.emptyList(),
                List.of(error),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                "proj-1"
            )
        );

        mockMvc.perform(get("/dashboard").with(csrf()))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString(LEGACY_ANALYSIS)))
            .andExpect(content().string(not(containsString("Analysis unavailable."))))
            .andExpect(content().string(not(containsString("Category of your error"))))
            .andExpect(content().string(not(containsString("What this error is and why it happens"))))
            .andExpect(content().string(not(containsString("Use this prompt in your AI agent to investigate and fix the error."))))
            .andExpect(content().string(not(containsString("data-ai-expandable=\"explanation\""))))
            .andExpect(content().string(not(containsString("data-ai-expandable=\"prompt\""))));
    }

    @Test
    @WithMockUser(username = "user@example.com")
    void rendersCompactUnavailableAiStateOnDashboard() throws Exception {
        Subscription sub = buildSubscription(Plan.FREE, 123L);
        ErrorDocument error = dashboardError();
        error.setAnalysisStatus(ErrorAnalysisStatus.FAILED);

        when(getDashboardUseCase.execute(any())).thenReturn(
            new GetDashboardUseCase.Output(
                sub,
                5000L,
                12,
                Collections.emptyList(),
                List.of(error),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                "proj-1"
            )
        );

        mockMvc.perform(get("/dashboard").with(csrf()))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("Unlock AI analysis")))
            .andExpect(content().string(containsString("errly Free does not run AI analysis today.")))
            .andExpect(content().string(not(containsString(STRUCTURED_CATEGORY))))
            .andExpect(content().string(not(containsString(STRUCTURED_EXPLANATION))))
            .andExpect(content().string(not(containsString(STRUCTURED_PROMPT))))
            .andExpect(content().string(not(containsString(LEGACY_ANALYSIS))))
            .andExpect(content().string(not(containsString("data-ai-expandable=\"explanation\""))))
            .andExpect(content().string(not(containsString("data-ai-expandable=\"prompt\""))));
    }

    @Test
    @WithMockUser(username = "user@example.com")
    void rendersStructuredAiAnalysisWhenOnlyExplanationIsAvailable() throws Exception {
        Subscription sub = buildSubscription(Plan.FREE, 123L);
        ErrorDocument error = dashboardError();
        error.setAnalysisStatus(ErrorAnalysisStatus.COMPLETED);
        error.setAnalysisExplanation(STRUCTURED_EXPLANATION);

        when(getDashboardUseCase.execute(any())).thenReturn(
            new GetDashboardUseCase.Output(
                sub,
                5000L,
                12,
                Collections.emptyList(),
                List.of(error),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                "proj-1"
            )
        );

        mockMvc.perform(get("/dashboard").with(csrf()))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString(STRUCTURED_EXPLANATION)))
            .andExpect(content().string(not(containsString("Analysis unavailable."))))
            .andExpect(content().string(not(containsString("Category of your error"))))
            .andExpect(content().string(not(containsString(STRUCTURED_PROMPT))))
            .andExpect(content().string(not(containsString(LEGACY_ANALYSIS))))
            .andExpect(content().string(containsString("data-ai-expandable=\"explanation\"")))
            .andExpect(content().string(not(containsString("data-ai-expandable=\"prompt\""))));
    }

    @Test
    @WithMockUser(username = "user@example.com")
    void rendersErrorStatusTabsWithCounts() throws Exception {
        Subscription sub = buildSubscription(Plan.FREE, 123L);
        ErrorDocument currentError = dashboardError();
        currentError.setId("err-current");
        ErrorDocument ignoredError = dashboardError();
        ignoredError.setId("err-ignored");
        ErrorDocument resolvedError = dashboardError();
        resolvedError.setId("err-resolved");

        when(getDashboardUseCase.execute(any())).thenReturn(
            new GetDashboardUseCase.Output(
                sub,
                5000L,
                12,
                Collections.emptyList(),
                List.of(currentError),
                List.of(ignoredError),
                List.of(resolvedError),
                Collections.emptyList(),
                "proj-1"
            )
        );

        mockMvc.perform(get("/dashboard").with(csrf()))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("Current errors (1)")))
            .andExpect(content().string(containsString("Ignored errors (1)")))
            .andExpect(content().string(containsString("Resolved errors (1)")));
    }

    @Test
    @WithMockUser(username = "user@example.com")
    void rendersRuleActionsOnlyForCurrentErrors() throws Exception {
        Subscription sub = buildSubscription(Plan.FREE, 123L);
        ErrorDocument currentError = dashboardError();
        currentError.setId("err-current");
        ErrorDocument ignoredError = dashboardError();
        ignoredError.setId("err-ignored");

        when(getDashboardUseCase.execute(any())).thenReturn(
            new GetDashboardUseCase.Output(
                sub,
                5000L,
                12,
                Collections.emptyList(),
                List.of(currentError),
                List.of(ignoredError),
                Collections.emptyList(),
                Collections.emptyList(),
                "proj-1"
            )
        );

        mockMvc.perform(get("/dashboard").with(csrf()))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("form-ignore-err-current")))
            .andExpect(content().string(containsString("form-resolve-err-current")))
            .andExpect(content().string(not(containsString("form-ignore-err-ignored"))))
            .andExpect(content().string(not(containsString("form-resolve-err-ignored"))));
    }

    @Test
    @WithMockUser(username = "user@example.com")
    void rendersStatusSpecificEmptyStateCopy() throws Exception {
        Subscription sub = buildSubscription(Plan.FREE, 123L);

        when(getDashboardUseCase.execute(any())).thenReturn(
            new GetDashboardUseCase.Output(
                sub,
                5000L,
                12,
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                "proj-1"
            )
        );

        mockMvc.perform(get("/dashboard"))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("No current errors")))
            .andExpect(content().string(containsString("No ignored errors")))
            .andExpect(content().string(containsString("No resolved errors")));
    }
}

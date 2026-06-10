package io.errly.backend.controllers;

import io.errly.backend.application.usecase.dashboard.GetDashboardUseCase;
import io.errly.backend.application.usecase.dashboard.GetErrorDetailUseCase;
import io.errly.backend.application.usecase.dashboard.GetTrackedMethodDetailUseCase;
import io.errly.backend.application.usecase.errorrule.IgnoreErrorUseCase;
import io.errly.backend.application.usecase.metrics.GetMetricsUseCase;
import io.errly.backend.application.usecase.errorrule.ReopenIgnoredErrorUseCase;
import io.errly.backend.application.usecase.errorrule.ResolveErrorUseCase;
import io.errly.backend.domain.ErrorAnalysisStatus;
import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.Plan;
import io.errly.backend.domain.Project;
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
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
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
    private static final String STRUCTURED_WHAT_IS_IT = "This error is a null dereference during charge execution.";
    private static final String STRUCTURED_WHY_IT_HAPPENED = "A required dependency is not initialized before the request reaches the billing service.";
    private static final String STRUCTURED_PROMPT = "Inspect BillingService.charge, identify which dependency is null at line 42, trace the request setup for missing initialization, and add validation or initialization before invoking the charge flow.";
    private static final String CLIENT_INPUT_CATEGORY = "Client Input Error";
    private static final String CLIENT_INPUT_WHAT_IS_IT = "The request failed validation.";
    private static final String CLIENT_INPUT_WHY_IT_HAPPENED = "The client sent input that does not match the endpoint contract.";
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
    GetMetricsUseCase getMetricsUseCase;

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

    private Project project(String id, String name) {
        Project project = new Project();
        ReflectionTestUtils.setField(project, "id", id);
        project.setName(name);
        return project;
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

    private String matchOrFail(String html, String regex, String description) {
        Matcher matcher = Pattern.compile(regex, Pattern.DOTALL).matcher(html);
        assertTrue(matcher.find(), "expected " + description);
        return matcher.group();
    }

    private boolean hasTag(String html, String tagName, String requiredText, String... attributeSnippets) {
        Matcher matcher = Pattern.compile("<" + tagName + "\\b[^>]*>.*?</" + tagName + ">", Pattern.DOTALL).matcher(html);
        while (matcher.find()) {
            String tag = matcher.group();
            if (!tag.contains(requiredText)) {
                continue;
            }
            boolean matches = true;
            for (String attributeSnippet : attributeSnippets) {
                if (!tag.contains(attributeSnippet)) {
                    matches = false;
                    break;
                }
            }
            if (matches) {
                return true;
            }
        }
        return false;
    }

    private boolean hasOpeningTag(String html, String tagName, String... attributeSnippets) {
        Matcher matcher = Pattern.compile("<" + tagName + "\\b[^>]*>", Pattern.DOTALL).matcher(html);
        while (matcher.find()) {
            String tag = matcher.group();
            boolean matches = true;
            for (String attributeSnippet : attributeSnippets) {
                if (!tag.contains(attributeSnippet)) {
                    matches = false;
                    break;
                }
            }
            if (matches) {
                return true;
            }
        }
        return false;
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
        ErrorDocument error = dashboardError();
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
                        null
                )
        );

        mockMvc.perform(get("/dashboard").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Unlock AI analysis")))
                .andExpect(content().string(containsString("Upgrade to errly Pro to smart monitoring with AI analysis.")))
                .andExpect(result -> {
                    String html = result.getResponse().getContentAsString();
                    String marketingBlock = matchOrFail(html, "<div class=\"upgrade-inline\">.*?</div>", "free-plan marketing block");
                    assertTrue(marketingBlock.contains("Upgrade to errly Pro"), "expected inline upgrade CTA text");
                    assertTrue(marketingBlock.contains("href=\"/upgrade\""), "expected inline upgrade CTA link");
                });
    }

    @Test
    @WithMockUser(username = "user@example.com")
    void rendersProjectSidebarNavigationWithSettingsLinksAndNavbarActions() throws Exception {
        Subscription sub = buildSubscription(Plan.PRO, 123L);

        when(getDashboardUseCase.execute(any())).thenReturn(
            new GetDashboardUseCase.Output(
                sub,
                5000L,
                12,
                List.of(project("proj-1", "Checkout API"), project("proj-2", "Worker Sync")),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                "proj-2"
            )
        );

        mockMvc.perform(get("/dashboard"))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("class=\"dashboard-shell\"")))
            .andExpect(content().string(containsString("class=\"project-sidebar\"")))
            .andExpect(content().string(containsString("class=\"project-sidebar-title\">Projects<")))
            .andExpect(content().string(containsString(".dashboard-shell")))
            .andExpect(content().string(containsString("grid-template-columns: 248px minmax(0, 1fr)")))
            .andExpect(content().string(containsString(".project-switch-card.active")))
            .andExpect(content().string(containsString("@media (max-width: 960px)")))
            .andExpect(content().string(containsString("overflow-x: auto")))
            .andExpect(content().string(containsString("href=\"/dashboard?projectId=proj-1\"")))
            .andExpect(content().string(containsString("href=\"/dashboard?projectId=proj-2\"")))
            .andExpect(content().string(containsString("href=\"/projects/proj-1/settings\"")))
            .andExpect(content().string(containsString("href=\"/projects/proj-2/settings\"")))
            .andExpect(content().string(containsString("aria-label=\"Project settings for Checkout API\"")))
            .andExpect(content().string(containsString("aria-label=\"Project settings for Worker Sync\"")))
            .andExpect(content().string(containsString("href=\"/account/settings\"")))
            .andExpect(content().string(containsString(">Upgrade to errly Pro<")))
            .andExpect(content().string(containsString("href=\"/projects/new\"")))
            .andExpect(result -> {
                String html = result.getResponse().getContentAsString();
                String activeRow = matchOrFail(html, "<div class=\"project-switch-card active\">.*?</div>", "active project row");
                assertTrue(activeRow.contains("Worker Sync"), "expected the selected project name in the active row");
                assertTrue(activeRow.contains("href=\"/projects/proj-2/settings\""), "expected the selected project settings link in the active row");
                assertTrue(activeRow.contains("aria-label=\"Project settings for Worker Sync\""), "expected the selected project aria label in the active row");
                assertFalse(activeRow.contains("Checkout API"), "expected only the selected project in the active row");
            });
    }

    @Test
    @WithMockUser(username = "user@example.com")
    void keepsNewProjectActionAvailableWhenProjectListIsEmpty() throws Exception {
        Subscription sub = buildSubscription(Plan.PRO, 123L);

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
            .andExpect(content().string(containsString("class=\"project-sidebar\"")))
            .andExpect(result -> {
                String html = result.getResponse().getContentAsString();
                String sidebar = matchOrFail(html, "<aside class=\"project-sidebar\">.*?</aside>", "project sidebar");
                assertTrue(sidebar.contains("class=\"project-sidebar-new\""), "expected a sidebar-local new project CTA");
                assertTrue(sidebar.contains("href=\"/projects/new\""), "expected the sidebar CTA to link to project creation");
                assertTrue(sidebar.contains("+ New project"), "expected the sidebar CTA copy");
            });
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
    void rendersStructuredAiAnalysisInsideDashboardErrorCardForProPlan() throws Exception {
        Subscription sub = buildSubscription(Plan.PRO, 123L);
        ErrorDocument error = dashboardError();
        error.setAnalysisStatus(ErrorAnalysisStatus.COMPLETED);
        error.setAnalysisCategory(STRUCTURED_CATEGORY);
        error.setWhatIsIt(STRUCTURED_WHAT_IS_IT);
        error.setWhyItHappened(STRUCTURED_WHY_IT_HAPPENED);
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
            .andExpect(content().string(containsString(STRUCTURED_WHAT_IS_IT)))
            .andExpect(content().string(containsString(STRUCTURED_WHY_IT_HAPPENED)))
            .andExpect(content().string(containsString(STRUCTURED_PROMPT)))
            .andExpect(content().string(containsString("toggleAiPanel(this)")))
            .andExpect(content().string(containsString("copyAiAnalysis(event, this)")))
            .andExpect(content().string(containsString("ai-analysis-copy-btn")))
            .andExpect(content().string(containsString("data-copy-text")))
            .andExpect(content().string(not(containsString(LEGACY_ANALYSIS))))
            .andExpect(content().string(not(containsString("Analysis unavailable."))))
            .andExpect(content().string(containsString("data-ai-expandable=\"explanation\"")))
            .andExpect(content().string(containsString("data-ai-expandable=\"why\"")))
            .andExpect(content().string(containsString("data-ai-expandable=\"prompt\"")));
    }

    @Test
    @WithMockUser(username = "user@example.com")
    void rendersClientInputGuidanceInsideDashboardErrorCardWithoutPromptSectionForProPlan() throws Exception {
        Subscription sub = buildSubscription(Plan.PRO, 123L);
        ErrorDocument error = dashboardError();
        error.setAnalysisStatus(ErrorAnalysisStatus.COMPLETED);
        error.setAnalysisCategory(CLIENT_INPUT_CATEGORY);
        error.setWhatIsIt(CLIENT_INPUT_WHAT_IS_IT);
        error.setWhyItHappened(CLIENT_INPUT_WHY_IT_HAPPENED);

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
            .andExpect(content().string(containsString(CLIENT_INPUT_CATEGORY)))
            .andExpect(content().string(containsString(CLIENT_INPUT_WHAT_IS_IT)))
            .andExpect(content().string(containsString(CLIENT_INPUT_WHY_IT_HAPPENED)))
            .andExpect(content().string(containsString("What is it")))
            .andExpect(content().string(containsString("Why it happened")))
            .andExpect(content().string(containsString("Location")))
            .andExpect(content().string(not(containsString(STRUCTURED_PROMPT))))
            .andExpect(content().string(not(containsString("Investigation prompt"))))
            .andExpect(content().string(not(containsString("data-ai-expandable=\"prompt\""))))
            .andExpect(content().string(not(containsString("data-ai-expandable=\"client-input-guidance\""))));
    }

    @Test
    @WithMockUser(username = "user@example.com")
    void rendersLegacyAiAnalysisFallbackOnDashboardForProPlan() throws Exception {
        Subscription sub = buildSubscription(Plan.PRO, 123L);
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
            .andExpect(content().string(not(containsString("What is it"))))
            .andExpect(content().string(not(containsString("Why it happened"))))
            .andExpect(content().string(not(containsString("Investigation prompt"))))
            .andExpect(content().string(not(containsString("data-ai-expandable=\"explanation\""))))
            .andExpect(content().string(not(containsString("data-ai-expandable=\"why\""))))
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
            .andExpect(content().string(containsString("Upgrade to errly Pro to smart monitoring with AI analysis.")))
            .andExpect(content().string(not(containsString(STRUCTURED_CATEGORY))))
            .andExpect(content().string(not(containsString(STRUCTURED_WHAT_IS_IT))))
            .andExpect(content().string(not(containsString(STRUCTURED_WHY_IT_HAPPENED))))
            .andExpect(content().string(not(containsString(STRUCTURED_PROMPT))))
            .andExpect(content().string(not(containsString(LEGACY_ANALYSIS))))
            .andExpect(content().string(not(containsString("data-ai-expandable=\"explanation\""))))
            .andExpect(content().string(not(containsString("data-ai-expandable=\"why\""))))
            .andExpect(content().string(not(containsString("data-ai-expandable=\"prompt\""))));
    }

    @Test
    @WithMockUser(username = "user@example.com")
    void hidesPersistedStructuredAiAnalysisOnDashboardForFreePlan() throws Exception {
        Subscription sub = buildSubscription(Plan.FREE, 123L);
        ErrorDocument error = dashboardError();
        error.setAnalysisStatus(ErrorAnalysisStatus.COMPLETED);
        error.setAnalysisCategory(STRUCTURED_CATEGORY);
        error.setWhatIsIt(STRUCTURED_WHAT_IS_IT);
        error.setWhyItHappened(STRUCTURED_WHY_IT_HAPPENED);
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
            .andExpect(content().string(containsString("Unlock AI analysis")))
            .andExpect(content().string(not(containsString(STRUCTURED_CATEGORY))))
            .andExpect(content().string(not(containsString(STRUCTURED_WHAT_IS_IT))))
            .andExpect(content().string(not(containsString(STRUCTURED_WHY_IT_HAPPENED))))
            .andExpect(content().string(not(containsString(STRUCTURED_PROMPT))))
            .andExpect(content().string(not(containsString("data-ai-expandable=\"explanation\""))))
            .andExpect(content().string(not(containsString("data-ai-expandable=\"why\""))))
            .andExpect(content().string(not(containsString("data-ai-expandable=\"prompt\""))));
    }

    @Test
    @WithMockUser(username = "user@example.com")
    void hidesPersistedLegacyAiAnalysisOnDashboardForFreePlan() throws Exception {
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
            .andExpect(content().string(containsString("Unlock AI analysis")))
            .andExpect(content().string(not(containsString(LEGACY_ANALYSIS))))
            .andExpect(content().string(not(containsString("Analysis unavailable."))));
    }

    @Test
    @WithMockUser(username = "user@example.com")
    void rendersAnalysisUnavailableFallbackForNonFreePlans() throws Exception {
        Subscription sub = buildSubscription(Plan.PRO, 123L);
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
            .andExpect(content().string(containsString("Analysis unavailable.")))
            .andExpect(content().string(not(containsString("Unlock AI analysis"))))
            .andExpect(content().string(not(containsString(STRUCTURED_WHAT_IS_IT))))
            .andExpect(content().string(not(containsString(STRUCTURED_WHY_IT_HAPPENED))))
            .andExpect(content().string(not(containsString(LEGACY_ANALYSIS))));
    }

    @Test
    @WithMockUser(username = "user@example.com")
    void rendersAnalysisUnavailableFallbackInsideIgnoredAndResolvedPanels() throws Exception {
        Subscription sub = buildSubscription(Plan.PRO, 123L);
        ErrorDocument ignoredError = dashboardError();
        ignoredError.setId("err-ignored");
        ignoredError.setAnalysisStatus(ErrorAnalysisStatus.FAILED);
        ErrorDocument resolvedError = dashboardError();
        resolvedError.setId("err-resolved");
        resolvedError.setAnalysisStatus(ErrorAnalysisStatus.FAILED);

        when(getDashboardUseCase.execute(any())).thenReturn(
            new GetDashboardUseCase.Output(
                sub,
                5000L,
                12,
                Collections.emptyList(),
                Collections.emptyList(),
                List.of(ignoredError),
                List.of(resolvedError),
                Collections.emptyList(),
                "proj-1"
            )
        );

        mockMvc.perform(get("/dashboard").with(csrf()))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("Ignored errors (1)")))
            .andExpect(content().string(containsString("Resolved errors (1)")))
            .andExpect(result -> {
                String html = result.getResponse().getContentAsString();
                assertTrue(hasTag(html, "section", "Analysis unavailable.", "data-error-tab-panel=\"ignored\""),
                    "expected unavailable fallback in ignored panel");
                assertTrue(hasTag(html, "section", "Analysis unavailable.", "data-error-tab-panel=\"resolved\""),
                    "expected unavailable fallback in resolved panel");
                assertFalse(hasTag(html, "section", "Unlock AI analysis", "data-error-tab-panel=\"ignored\""),
                    "expected non-free ignored panel to avoid free-plan marketing");
                assertFalse(hasTag(html, "section", "Unlock AI analysis", "data-error-tab-panel=\"resolved\""),
                    "expected non-free resolved panel to avoid free-plan marketing");
            });
    }

    @Test
    @WithMockUser(username = "user@example.com")
    void rendersStructuredAiAnalysisWhenOnlyExplanationIsAvailableForProPlan() throws Exception {
        Subscription sub = buildSubscription(Plan.PRO, 123L);
        ErrorDocument error = dashboardError();
        error.setAnalysisStatus(ErrorAnalysisStatus.COMPLETED);
        error.setWhatIsIt(STRUCTURED_WHAT_IS_IT);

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
            .andExpect(content().string(containsString(STRUCTURED_WHAT_IS_IT)))
            .andExpect(content().string(not(containsString("Analysis unavailable."))))
            .andExpect(content().string(not(containsString("Category of your error"))))
            .andExpect(content().string(not(containsString(STRUCTURED_PROMPT))))
            .andExpect(content().string(not(containsString(LEGACY_ANALYSIS))))
            .andExpect(content().string(containsString("data-ai-expandable=\"explanation\"")))
            .andExpect(content().string(not(containsString("data-ai-expandable=\"why\""))))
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
            .andExpect(content().string(containsString("Resolved errors (1)")))
            .andExpect(content().string(containsString("switchErrorTab('current')")))
            .andExpect(content().string(containsString("switchErrorTab('ignored')")))
            .andExpect(content().string(containsString("switchErrorTab('resolved')")))
            .andExpect(result -> {
                String html = result.getResponse().getContentAsString();
                assertTrue(hasTag(html, "button", "Current errors (1)", "data-error-tab-button=\"current\"", "error-status-tab", "active"),
                    "expected current tab button with default active state");
                assertTrue(hasTag(html, "button", "Ignored errors (1)", "data-error-tab-button=\"ignored\"", "error-status-tab", "ignored"),
                    "expected ignored tab button hook");
                assertTrue(hasTag(html, "button", "Resolved errors (1)", "data-error-tab-button=\"resolved\"", "error-status-tab", "resolved"),
                    "expected resolved tab button hook");
                assertTrue(hasOpeningTag(html, "section", "data-error-tab-panel=\"current\"", "error-tab-panel", "active"),
                    "expected current panel default active state");
                assertTrue(hasOpeningTag(html, "section", "data-error-tab-panel=\"ignored\"", "error-tab-panel"),
                    "expected ignored panel hook");
                assertTrue(hasOpeningTag(html, "section", "data-error-tab-panel=\"resolved\"", "error-tab-panel"),
                    "expected resolved panel hook");
                assertTrue(html.contains("document.querySelectorAll('[data-error-tab-button]')"), "expected tab button switching hook");
                assertTrue(html.contains("document.querySelectorAll('[data-error-tab-panel]')"), "expected tab panel switching hook");
            });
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
            .andExpect(content().string(containsString("form-reopen-err-ignored")))
            .andExpect(content().string(not(containsString("form-ignore-err-ignored"))))
            .andExpect(content().string(not(containsString("form-resolve-err-ignored"))))
            .andExpect(content().string(not(containsString("form-reopen-err-current"))))
            .andExpect(content().string(containsString("Move to current")));
    }

    @Test
    @WithMockUser(username = "user@example.com")
    void rendersRuleActionsWithMoreProminentVisualTreatment() throws Exception {
        Subscription sub = buildSubscription(Plan.FREE, 123L);
        ErrorDocument currentError = dashboardError();
        currentError.setId("err-current");

        when(getDashboardUseCase.execute(any())).thenReturn(
            new GetDashboardUseCase.Output(
                sub,
                5000L,
                12,
                Collections.emptyList(),
                List.of(currentError),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                "proj-1"
            )
        );

        mockMvc.perform(get("/dashboard").with(csrf()))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString(".btn-rule.ignore {")))
            .andExpect(content().string(containsString("background: rgba(245,158,11,0.12);")))
            .andExpect(content().string(containsString("color: #fcd34d;")))
            .andExpect(content().string(containsString(".btn-rule.resolve {")))
            .andExpect(content().string(containsString("background: rgba(52,211,153,0.12);")))
            .andExpect(content().string(containsString(".btn-rule.reopen {")))
            .andExpect(content().string(containsString("background: rgba(224,52,52,0.12);")))
            .andExpect(content().string(containsString("color: var(--red);")))
            .andExpect(content().string(containsString("box-shadow: 0 8px 20px rgba(0,0,0,0.16);")))
            .andExpect(content().string(containsString("transform: translateY(-1px);")));
    }

    @Test
    @WithMockUser(username = "user@example.com")
    void rendersIgnoreConfirmationButtonWithYellowTone() throws Exception {
        Subscription sub = buildSubscription(Plan.FREE, 123L);
        ErrorDocument currentError = dashboardError();
        currentError.setId("err-current");

        when(getDashboardUseCase.execute(any())).thenReturn(
            new GetDashboardUseCase.Output(
                sub,
                5000L,
                12,
                Collections.emptyList(),
                List.of(currentError),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                "proj-1"
            )
        );

        mockMvc.perform(get("/dashboard").with(csrf()))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString(".btn-confirm.ignore { background: #fcd34d; color: #1f2937; }")));
    }

    @Test
    @WithMockUser(username = "user@example.com")
    void rendersReopenConfirmationButtonWithErrorRedTone() throws Exception {
        Subscription sub = buildSubscription(Plan.FREE, 123L);
        ErrorDocument ignoredError = dashboardError();
        ignoredError.setId("err-ignored");

        when(getDashboardUseCase.execute(any())).thenReturn(
            new GetDashboardUseCase.Output(
                sub,
                5000L,
                12,
                Collections.emptyList(),
                Collections.emptyList(),
                List.of(ignoredError),
                Collections.emptyList(),
                Collections.emptyList(),
                "proj-1"
            )
        );

        mockMvc.perform(get("/dashboard").with(csrf()))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString(".btn-confirm.reopen { background: var(--red); color: #fff; }")));
    }

    @Test
    @WithMockUser(username = "user@example.com")
    void rendersResolvedCardsWithGreenAccentTone() throws Exception {
        Subscription sub = buildSubscription(Plan.FREE, 123L);
        ErrorDocument resolvedError = dashboardError();
        resolvedError.setId("err-resolved");

        when(getDashboardUseCase.execute(any())).thenReturn(
            new GetDashboardUseCase.Output(
                sub,
                5000L,
                12,
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                List.of(resolvedError),
                Collections.emptyList(),
                "proj-1"
            )
        );

        mockMvc.perform(get("/dashboard").with(csrf()))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("[data-error-tab-panel=\"resolved\"] .error-card {")))
            .andExpect(content().string(containsString("border-left-color: var(--green);")))
            .andExpect(content().string(containsString("[data-error-tab-panel=\"resolved\"] .error-card:hover,")))
            .andExpect(content().string(containsString("[data-error-tab-panel=\"resolved\"] .error-card.spike {")))
            .andExpect(content().string(containsString("[data-error-tab-panel=\"resolved\"] .hit-num {")))
            .andExpect(content().string(containsString("color: var(--green);")));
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

    @Test
    @WithMockUser(username = "user@example.com")
    void rendersLogoutAsPostFormInsteadOfGetLink() throws Exception {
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

        mockMvc.perform(get("/dashboard").with(csrf()))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("action=\"/auth/logout\"")))
            .andExpect(content().string(containsString("method=\"post\"")))
            .andExpect(content().string(not(containsString("href=\"/auth/logout\""))));
    }
}

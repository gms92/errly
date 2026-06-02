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
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Optional;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@WebMvcTest(controllers = DashboardController.class, excludeAutoConfiguration = UserDetailsServiceAutoConfiguration.class)
@Import(ErrorDetailControllerTest.TestSecurityConfig.class)
class ErrorDetailControllerTest {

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
    SubscriptionRepositoryPort subscriptionRepo;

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

    private Subscription subscription(Plan plan, String userId) {
        Subscription subscription = new Subscription();
        subscription.setPlan(plan);
        subscription.setUserId(userId);
        return subscription;
    }

    @Test
    @WithMockUser(username = "user@example.com")
    void errorDetailRendersStructuredAnalysisSections() throws Exception {
        User user = buildUserWithId("user-1");
        ErrorDocument error = new ErrorDocument();
        error.setId("err-1");
        error.setProjectId("proj-1");
        error.setExceptionClass("java.lang.NullPointerException");
        error.setMessage("null");
        error.setStacktrace("at Foo.bar(Foo.java:10)");
        error.setTopClass("Foo");
        error.setTopMethod("bar");
        error.setTopLine(10);
        error.setAnalysisStatus(ErrorAnalysisStatus.COMPLETED);
        error.setAnalysisCategory("Backend Bug");
        error.setAnalysisExplanation("This error is a null dereference during user save. It happens because the code reaches Foo.bar before validating a required dependency.");
        error.setAnalysisInvestigationPrompt("Investigate Foo.bar and the upstream request mapping, identify which object is null at the failing line, and adjust validation or initialization so the dereference only happens with valid state.");

        when(userRepo.findByEmail("user@example.com")).thenReturn(Optional.of(user));
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(subscription(Plan.PRO, "user-1")));
        when(getErrorDetailUseCase.execute(any())).thenReturn(new GetErrorDetailUseCase.Output(error));

        mockMvc.perform(get("/errors/err-1"))
                .andExpect(status().isOk())
                .andExpect(view().name("error-detail"))
                .andExpect(model().attribute("error", error))
                .andExpect(content().string(containsString("Category of your error")))
                .andExpect(content().string(containsString("Backend Bug")))
                .andExpect(content().string(containsString("What is this error and why did it happen?")))
                .andExpect(content().string(containsString("Use this prompt in your AI agent to investigate and fix the error.")))
                .andExpect(content().string(containsString("copyAiAnalysis(event, this)")))
                .andExpect(content().string(containsString("ai-analysis-copy-btn")))
                .andExpect(content().string(containsString("data-copy-text")))
                .andExpect(content().string(containsString("This error is a null dereference during user save.")))
                .andExpect(content().string(containsString("Investigate Foo.bar and the upstream request mapping")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("Probable root cause"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("Alternative hypotheses"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("Analysis unavailable."))));
    }

    @Test
    @WithMockUser(username = "user@example.com")
    void errorDetailRendersClientInputGuidanceInsteadOfInvestigationPrompt() throws Exception {
        User user = buildUserWithId("user-1");
        ErrorDocument error = new ErrorDocument();
        error.setId("err-client-input");
        error.setProjectId("proj-1");
        error.setExceptionClass("org.springframework.http.converter.HttpMessageNotReadableException");
        error.setMessage("JSON parse error");
        error.setStacktrace("at Foo.bar(Foo.java:10)");
        error.setTopClass("Foo");
        error.setTopMethod("bar");
        error.setTopLine(10);
        error.setAnalysisStatus(ErrorAnalysisStatus.COMPLETED);
        error.setAnalysisCategory("Client Input Error");
        error.setAnalysisExplanation("The request body could not be parsed because the client sent data that does not match the expected JSON contract.");
        error.setClientInputLikelyCause("The payload likely contains an invalid value or malformed JSON for a required field.");
        error.setClientInputNextCheck("Review the request contract for this endpoint, confirm the expected JSON shape, and inspect the 4xx response returned to the client.");

        when(userRepo.findByEmail("user@example.com")).thenReturn(Optional.of(user));
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(subscription(Plan.PRO, "user-1")));
        when(getErrorDetailUseCase.execute(any())).thenReturn(new GetErrorDetailUseCase.Output(error));

        mockMvc.perform(get("/errors/err-client-input"))
                .andExpect(status().isOk())
                .andExpect(view().name("error-detail"))
                .andExpect(content().string(containsString("Client Input Error")))
                .andExpect(content().string(containsString("What is this error and why did it happen?")))
                .andExpect(content().string(containsString("Likely cause and next check")))
                .andExpect(content().string(containsString("Likely cause")))
                .andExpect(content().string(containsString("Next check")))
                .andExpect(content().string(containsString("The payload likely contains an invalid value or malformed JSON for a required field.")))
                .andExpect(content().string(containsString("Review the request contract for this endpoint")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("Use this prompt in your AI agent to investigate and fix the error."))));
    }

    @Test
    @WithMockUser(username = "user@example.com")
    void errorDetailFallsBackToLegacyAnalysisText() throws Exception {
        User user = buildUserWithId("user-1");
        ErrorDocument error = new ErrorDocument();
        error.setId("err-legacy");
        error.setProjectId("proj-1");
        error.setExceptionClass("java.lang.IllegalStateException");
        error.setMessage("legacy");
        error.setStacktrace("at Foo.bar(Foo.java:10)");
        error.setTopClass("Foo");
        error.setTopMethod("bar");
        error.setTopLine(10);
        error.setAnalysis("Legacy free-text analysis.");

        when(userRepo.findByEmail("user@example.com")).thenReturn(Optional.of(user));
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(subscription(Plan.PRO, "user-1")));
        when(getErrorDetailUseCase.execute(any())).thenReturn(new GetErrorDetailUseCase.Output(error));

        mockMvc.perform(get("/errors/err-legacy"))
                .andExpect(status().isOk())
                .andExpect(view().name("error-detail"))
                .andExpect(content().string(containsString("AI analysis")))
                .andExpect(content().string(containsString("Legacy free-text analysis.")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("Category of your error"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("Use this prompt in your AI agent to investigate and fix the error."))))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("Analysis unavailable."))));
    }

    @Test
    @WithMockUser(username = "user@example.com")
    void errorDetailFallsBackToLegacyAnalysisWhenCompletedHasNoStructuredContent() throws Exception {
        User user = buildUserWithId("user-1");
        ErrorDocument error = new ErrorDocument();
        error.setId("err-completed-legacy");
        error.setProjectId("proj-1");
        error.setExceptionClass("java.lang.IllegalStateException");
        error.setMessage("legacy");
        error.setStacktrace("at Foo.bar(Foo.java:10)");
        error.setTopClass("Foo");
        error.setTopMethod("bar");
        error.setTopLine(10);
        error.setAnalysisStatus(ErrorAnalysisStatus.COMPLETED);
        error.setAnalysis("Legacy completed analysis.");

        when(userRepo.findByEmail("user@example.com")).thenReturn(Optional.of(user));
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(subscription(Plan.PRO, "user-1")));
        when(getErrorDetailUseCase.execute(any())).thenReturn(new GetErrorDetailUseCase.Output(error));

        mockMvc.perform(get("/errors/err-completed-legacy"))
                .andExpect(status().isOk())
                .andExpect(view().name("error-detail"))
                .andExpect(content().string(containsString("Legacy completed analysis.")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("Use this prompt in your AI agent to investigate and fix the error."))))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("Analysis unavailable."))));
    }

    @Test
    @WithMockUser(username = "user@example.com")
    void errorDetailShowsUnlockStateForFreePlanEvenWhenStructuredAnalysisExists() throws Exception {
        User user = buildUserWithId("user-1");
        ErrorDocument error = new ErrorDocument();
        error.setId("err-1");
        error.setProjectId("proj-1");
        error.setExceptionClass("java.lang.NullPointerException");
        error.setMessage("null");
        error.setStacktrace("at Foo.bar(Foo.java:10)");
        error.setTopClass("Foo");
        error.setTopMethod("bar");
        error.setTopLine(10);
        error.setAnalysisStatus(ErrorAnalysisStatus.COMPLETED);
        error.setAnalysisCategory("Backend Bug");
        error.setAnalysisExplanation("Persisted explanation");
        error.setAnalysisInvestigationPrompt("Persisted prompt");

        when(userRepo.findByEmail("user@example.com")).thenReturn(Optional.of(user));
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(subscription(Plan.FREE, "user-1")));
        when(getErrorDetailUseCase.execute(any())).thenReturn(new GetErrorDetailUseCase.Output(error));

        mockMvc.perform(get("/errors/err-1"))
                .andExpect(status().isOk())
                .andExpect(view().name("error-detail"))
                .andExpect(content().string(containsString("Unlock AI analysis")))
                .andExpect(content().string(containsString("Upgrade to errly Pro to smart monitoring with AI analysis.")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("Category of your error"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("Persisted explanation"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("Persisted prompt"))));
    }
}

package io.errly.backend.application.usecase.metrics;

import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.ErrorRule;
import io.errly.backend.domain.ErrorRuleStatus;
import io.errly.backend.domain.Plan;
import io.errly.backend.domain.Project;
import io.errly.backend.domain.Subscription;
import io.errly.backend.domain.User;
import io.errly.backend.domain.port.ErrorDocumentRepositoryPort;
import io.errly.backend.domain.port.ErrorRuleRepositoryPort;
import io.errly.backend.domain.port.ProjectRepositoryPort;
import io.errly.backend.domain.port.SubscriptionRepositoryPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GetMetricsUseCaseTest {

    @Test
    void returnsProAccountScopeSummaryTrendTopGroupsAndProjectsWithErrors() {
        UserRepositoryPort userRepo = mock(UserRepositoryPort.class);
        SubscriptionRepositoryPort subscriptionRepo = mock(SubscriptionRepositoryPort.class);
        ProjectRepositoryPort projectRepo = mock(ProjectRepositoryPort.class);
        ErrorDocumentRepositoryPort errorRepo = mock(ErrorDocumentRepositoryPort.class);
        ErrorRuleRepositoryPort errorRuleRepo = mock(ErrorRuleRepositoryPort.class);
        Clock clock = Clock.fixed(Instant.parse("2026-06-02T12:00:00Z"), ZoneOffset.UTC);

        User user = user("user-1", "user@example.com");
        Subscription subscription = subscription("user-1", Plan.PRO);
        Project checkout = project("proj-1", "Checkout API", user);
        Project billing = project("proj-2", "Billing Worker", user);

        ErrorDocument checkoutTimeout = error("err-1", "proj-1", "Timeout contacting gateway", "External Dependency Error",
                Instant.parse("2026-05-28T09:00:00Z"), Instant.parse("2026-06-01T14:00:00Z"), 12, "/api/checkout");
        ErrorDocument billingNull = error("err-2", "proj-2", "NullPointerException at invoice finalizer", "Backend Bug",
                Instant.parse("2026-05-15T09:00:00Z"), Instant.parse("2026-05-31T19:30:00Z"), 7, "/api/billing");
        ErrorRule resolvedBillingRule = resolvedRule("proj-2", "java.lang.NullPointerException", "/api/billing");

        when(userRepo.findByEmail("user@example.com")).thenReturn(Optional.of(user));
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(subscription));
        when(projectRepo.findByUserId("user-1")).thenReturn(List.of(checkout, billing));
        when(errorRepo.findByProjectIdOrderByLastSeenAtDesc("proj-1")).thenReturn(List.of(checkoutTimeout));
        when(errorRepo.findByProjectIdOrderByLastSeenAtDesc("proj-2")).thenReturn(List.of(billingNull));
        when(errorRuleRepo.findAllByProjectId("proj-1")).thenReturn(List.of());
        when(errorRuleRepo.findAllByProjectId("proj-2")).thenReturn(List.of(resolvedBillingRule));

        GetMetricsUseCase useCase = new GetMetricsUseCase(userRepo, subscriptionRepo, projectRepo, errorRepo, errorRuleRepo, clock);

        GetMetricsUseCase.Output output = useCase.execute(new GetMetricsUseCase.Input("user@example.com", null));

        assertThat(output.plan()).isEqualTo(Plan.PRO);
        assertThat(output.allProjectsEnabled()).isTrue();
        assertThat(output.categoryFilterEnabled()).isTrue();
        assertThat(output.selectedProjectId()).isEqualTo("all");
        assertThat(output.projects()).hasSize(2);
        assertThat(output.summary().totalErrors7d()).isEqualTo(12);
        assertThat(output.summary().totalErrors30d()).isEqualTo(12);
        assertThat(output.summary().resolvedErrors7d()).isEqualTo(1);
        assertThat(output.summary().resolvedErrors30d()).isEqualTo(1);
        assertThat(output.summary().returnedErrors7d()).isZero();
        assertThat(output.summary().returnedErrors30d()).isZero();
        assertThat(output.summariesByCategory()).containsKeys("Backend Bug", "External Dependency Error");
        assertThat(output.summariesByCategory().get("External Dependency Error").totalErrors7d()).isEqualTo(12);
        assertThat(output.summariesByCategory().get("Backend Bug").resolvedErrors30d()).isEqualTo(1);
        assertThat(output.summariesByCategory().get("Backend Bug").totalErrors30d()).isZero();
        assertThat(output.availableCategories()).containsExactly("Backend Bug", "External Dependency Error");
        assertThat(output.trend()).hasSize(30);
        assertThat(output.trend()).anySatisfy(point -> assertThat(point.activeCategoryOccurrences()).isNotEmpty());
        assertThat(output.trend()).anySatisfy(point -> assertThat(point.resolvedCategoryOccurrences()).isNotEmpty());
        assertThat(output.topErrorGroups()).hasSize(1);
        assertThat(output.projectsWithErrors()).extracting(GetMetricsUseCase.ProjectHealthRow::projectName)
                .containsExactly("Checkout API");
    }

    @Test
    void returnsFreeSingleProjectMetricsWithoutMultiProjectOrCategoryFeatures() {
        UserRepositoryPort userRepo = mock(UserRepositoryPort.class);
        SubscriptionRepositoryPort subscriptionRepo = mock(SubscriptionRepositoryPort.class);
        ProjectRepositoryPort projectRepo = mock(ProjectRepositoryPort.class);
        ErrorDocumentRepositoryPort errorRepo = mock(ErrorDocumentRepositoryPort.class);
        ErrorRuleRepositoryPort errorRuleRepo = mock(ErrorRuleRepositoryPort.class);
        Clock clock = Clock.fixed(Instant.parse("2026-06-02T12:00:00Z"), ZoneOffset.UTC);

        User user = user("user-1", "user@example.com");
        Subscription subscription = subscription("user-1", Plan.FREE);
        Project checkout = project("proj-1", "Checkout API", user);
        ErrorDocument checkoutTimeout = error("err-1", "proj-1", "Timeout contacting gateway", "External Dependency Error",
                Instant.parse("2026-05-28T09:00:00Z"), Instant.parse("2026-06-01T14:00:00Z"), 12, "/api/checkout");

        when(userRepo.findByEmail("user@example.com")).thenReturn(Optional.of(user));
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(subscription));
        when(projectRepo.findByUserId("user-1")).thenReturn(List.of(checkout));
        when(errorRepo.findByProjectIdOrderByLastSeenAtDesc("proj-1")).thenReturn(List.of(checkoutTimeout));
        when(errorRuleRepo.findAllByProjectId("proj-1")).thenReturn(List.of());

        GetMetricsUseCase useCase = new GetMetricsUseCase(userRepo, subscriptionRepo, projectRepo, errorRepo, errorRuleRepo, clock);

        GetMetricsUseCase.Output output = useCase.execute(new GetMetricsUseCase.Input("user@example.com", "all"));

        assertThat(output.plan()).isEqualTo(Plan.FREE);
        assertThat(output.allProjectsEnabled()).isFalse();
        assertThat(output.categoryFilterEnabled()).isFalse();
        assertThat(output.selectedProjectId()).isEqualTo("proj-1");
        assertThat(output.availableCategories()).isEmpty();
        assertThat(output.projectsWithErrors()).isEmpty();
        assertThat(output.topErrorGroups()).hasSize(1);
    }

    private User user(String id, String email) {
        User user = new User();
        ReflectionTestUtils.setField(user, "id", id);
        user.setEmail(email);
        return user;
    }

    private Subscription subscription(String userId, Plan plan) {
        Subscription subscription = new Subscription();
        subscription.setUserId(userId);
        subscription.setPlan(plan);
        return subscription;
    }

    private Project project(String id, String name, User user) {
        Project project = new Project();
        ReflectionTestUtils.setField(project, "id", id);
        project.setName(name);
        project.setUser(user);
        return project;
    }

    private ErrorDocument error(String id, String projectId, String message, String category,
                                Instant firstSeenAt, Instant lastSeenAt, long count, String endpoint) {
        ErrorDocument error = new ErrorDocument();
        error.setId(id);
        error.setProjectId(projectId);
        error.setMessage(message);
        error.setExceptionClass("java.lang.NullPointerException");
        error.setAnalysisCategory(category);
        error.setFirstSeenAt(firstSeenAt);
        error.setLastSeenAt(lastSeenAt);
        error.setCount(count);
        error.setRequest(Map.of("endpoint", endpoint));
        return error;
    }

    private ErrorRule resolvedRule(String projectId, String exceptionClass, String requestUri) {
        ErrorRule rule = new ErrorRule();
        rule.setProjectId(projectId);
        rule.setExceptionClass(exceptionClass);
        rule.setRequestUri(requestUri);
        rule.setStatus(ErrorRuleStatus.RESOLVED);
        ReflectionTestUtils.setField(rule, "createdAt", Instant.parse("2026-05-31T20:00:00Z"));
        return rule;
    }
}

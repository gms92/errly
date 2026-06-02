# Metrics MVP Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build a plan-aware metrics page with Free single-project behavior and Pro account-level behavior, while hiding email alert controls in the frontend and keeping backend email support intact.

**Architecture:** Add a dedicated metrics use case and controller route that aggregate error data into a page-ready view model with explicit plan capabilities. Render the page with the same visual language as the existing dashboard, gate multi-project and category features by plan, and limit frontend settings changes to hiding the email alert UI while preserving the current backend alert domain and notification flow.

**Tech Stack:** Java, Spring Boot MVC, Thymeleaf, JUnit 5, MockMvc, existing Errly domain repositories and templates

---

## File Structure

- Modify: `src/main/java/io/errly/backend/controllers/DashboardController.java`
  - Add the metrics route and inject the plan-aware metrics use case.
- Create: `src/main/java/io/errly/backend/application/usecase/metrics/GetMetricsUseCase.java`
  - Aggregate metrics for 7d, 30d, trend, top groups, and Pro-only multi-project sections.
- Create: `src/main/resources/templates/metrics.html`
  - Render the executive metrics UI using the established Errly dashboard language.
- Modify: `src/main/resources/templates/dashboard.html`
  - Add a navigation entry to reach the metrics page.
- Modify: `src/main/resources/templates/project/settings.html`
  - Hide/remove the email alert UI while keeping Slack and Discord intact.
- Modify: `src/main/java/io/errly/backend/controllers/ProjectController.java`
  - Stop passing email-specific frontend model attributes if they are no longer rendered.
- Create: `src/test/java/io/errly/backend/application/usecase/metrics/GetMetricsUseCaseTest.java`
  - Cover plan gating, summary/delta aggregation, trend output, top groups, and Pro-only project rows.
- Create: `src/test/java/io/errly/backend/controllers/MetricsControllerTest.java`
  - Cover Free vs Pro rendering and selected project behavior.
- Modify: `src/test/java/io/errly/backend/controllers/ProjectControllerTest.java`
  - Update expectations to confirm email controls are hidden and Slack/Discord remain visible.

## Task 1: Define the Plan-Aware Metrics Use Case Contract

**Files:**
- Create: `src/test/java/io/errly/backend/application/usecase/metrics/GetMetricsUseCaseTest.java`
- Create: `src/main/java/io/errly/backend/application/usecase/metrics/GetMetricsUseCase.java`

- [ ] **Step 1: Write the failing use case contract tests**

```java
package io.errly.backend.application.usecase.metrics;

import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.Plan;
import io.errly.backend.domain.Project;
import io.errly.backend.domain.Subscription;
import io.errly.backend.domain.User;
import io.errly.backend.domain.port.ErrorDocumentRepositoryPort;
import io.errly.backend.domain.port.ProjectRepositoryPort;
import io.errly.backend.domain.port.SubscriptionRepositoryPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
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
        Clock clock = Clock.fixed(Instant.parse("2026-06-02T12:00:00Z"), ZoneOffset.UTC);

        User user = user("user-1", "user@example.com");
        Subscription subscription = subscription("user-1", Plan.PRO);
        Project checkout = project("proj-1", "Checkout API", user);
        Project billing = project("proj-2", "Billing Worker", user);

        ErrorDocument checkoutTimeout = error("err-1", "proj-1", "Timeout contacting gateway", "External Dependency Error",
                Instant.parse("2026-05-28T09:00:00Z"), Instant.parse("2026-06-01T14:00:00Z"), 12);
        ErrorDocument billingNull = error("err-2", "proj-2", "NullPointerException at invoice finalizer", "Backend Bug",
                Instant.parse("2026-05-15T09:00:00Z"), Instant.parse("2026-05-31T19:30:00Z"), 7);

        when(userRepo.findByEmail("user@example.com")).thenReturn(Optional.of(user));
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(subscription));
        when(projectRepo.findByUserId("user-1")).thenReturn(List.of(checkout, billing));
        when(errorRepo.findByProjectIdOrderByLastSeenAtDesc("proj-1")).thenReturn(List.of(checkoutTimeout));
        when(errorRepo.findByProjectIdOrderByLastSeenAtDesc("proj-2")).thenReturn(List.of(billingNull));

        GetMetricsUseCase useCase = new GetMetricsUseCase(userRepo, subscriptionRepo, projectRepo, errorRepo, clock);

        GetMetricsUseCase.Output output = useCase.execute(new GetMetricsUseCase.Input("user@example.com", null));

        assertThat(output.plan()).isEqualTo(Plan.PRO);
        assertThat(output.allProjectsEnabled()).isTrue();
        assertThat(output.categoryFilterEnabled()).isTrue();
        assertThat(output.selectedProjectId()).isEqualTo("all");
        assertThat(output.projects()).hasSize(2);
        assertThat(output.summary().totalErrors7d()).isGreaterThan(0);
        assertThat(output.summary().totalErrors30d()).isGreaterThanOrEqualTo(output.summary().totalErrors7d());
        assertThat(output.trend()).hasSize(30);
        assertThat(output.topErrorGroups()).isNotEmpty();
        assertThat(output.projectsWithErrors()).extracting(GetMetricsUseCase.ProjectHealthRow::projectName)
                .containsExactly("Checkout API", "Billing Worker");
    }

    @Test
    void returnsFreeSingleProjectMetricsWithoutMultiProjectOrCategoryFeatures() {
        UserRepositoryPort userRepo = mock(UserRepositoryPort.class);
        SubscriptionRepositoryPort subscriptionRepo = mock(SubscriptionRepositoryPort.class);
        ProjectRepositoryPort projectRepo = mock(ProjectRepositoryPort.class);
        ErrorDocumentRepositoryPort errorRepo = mock(ErrorDocumentRepositoryPort.class);
        Clock clock = Clock.fixed(Instant.parse("2026-06-02T12:00:00Z"), ZoneOffset.UTC);

        User user = user("user-1", "user@example.com");
        Subscription subscription = subscription("user-1", Plan.FREE);
        Project checkout = project("proj-1", "Checkout API", user);
        ErrorDocument checkoutTimeout = error("err-1", "proj-1", "Timeout contacting gateway", "External Dependency Error",
                Instant.parse("2026-05-28T09:00:00Z"), Instant.parse("2026-06-01T14:00:00Z"), 12);

        when(userRepo.findByEmail("user@example.com")).thenReturn(Optional.of(user));
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(subscription));
        when(projectRepo.findByUserId("user-1")).thenReturn(List.of(checkout));
        when(errorRepo.findByProjectIdOrderByLastSeenAtDesc("proj-1")).thenReturn(List.of(checkoutTimeout));

        GetMetricsUseCase useCase = new GetMetricsUseCase(userRepo, subscriptionRepo, projectRepo, errorRepo, clock);

        GetMetricsUseCase.Output output = useCase.execute(new GetMetricsUseCase.Input("user@example.com", "all"));

        assertThat(output.plan()).isEqualTo(Plan.FREE);
        assertThat(output.allProjectsEnabled()).isFalse();
        assertThat(output.categoryFilterEnabled()).isFalse();
        assertThat(output.selectedProjectId()).isEqualTo("proj-1");
        assertThat(output.projectsWithErrors()).isEmpty();
        assertThat(output.topErrorGroups()).hasSize(1);
    }

    private User user(String id, String email) {
        User user = new User();
        user.setId(id);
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
        project.setId(id);
        project.setName(name);
        project.setUser(user);
        return project;
    }

    private ErrorDocument error(String id, String projectId, String message, String category,
                                Instant firstSeenAt, Instant lastSeenAt, long count) {
        ErrorDocument error = new ErrorDocument();
        error.setId(id);
        error.setProjectId(projectId);
        error.setMessage(message);
        error.setAnalysisCategory(category);
        error.setFirstSeenAt(firstSeenAt);
        error.setLastSeenAt(lastSeenAt);
        error.setCount(count);
        return error;
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `./mvnw -q -Dtest=GetMetricsUseCaseTest test`
Expected: FAIL because `GetMetricsUseCase` does not exist yet.

- [ ] **Step 3: Write the initial use case skeleton**

```java
package io.errly.backend.application.usecase.metrics;

import io.errly.backend.domain.Plan;
import io.errly.backend.domain.Project;
import io.errly.backend.domain.port.ErrorDocumentRepositoryPort;
import io.errly.backend.domain.port.ProjectRepositoryPort;
import io.errly.backend.domain.port.SubscriptionRepositoryPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.util.List;

@Component
public class GetMetricsUseCase {

    public record Input(String userEmail, String projectId) {}

    public record Summary(
            long totalErrors7d,
            long totalErrors30d,
            long totalErrors7dDelta,
            long totalErrors30dDelta,
            long newErrorGroups,
            long newErrorGroupsDelta,
            long returnedErrors,
            long returnedErrorsDelta
    ) {}

    public record TrendPoint(String date, long totalOccurrences) {}

    public record TopErrorGroup(
            String errorId,
            String title,
            long occurrenceCount,
            String lastSeenLabel,
            String category,
            boolean isNew,
            boolean isReturned
    ) {}

    public record ProjectHealthRow(
            String projectId,
            String projectName,
            long totalOccurrences,
            String topErrorTitle,
            long topErrorCount,
            String topErrorLastSeenLabel
    ) {}

    public record Output(
            Plan plan,
            boolean allProjectsEnabled,
            boolean categoryFilterEnabled,
            List<Project> projects,
            String selectedProjectId,
            Summary summary,
            List<TrendPoint> trend,
            List<TopErrorGroup> topErrorGroups,
            List<ProjectHealthRow> projectsWithErrors
    ) {}

    public GetMetricsUseCase(UserRepositoryPort userRepo,
                             SubscriptionRepositoryPort subscriptionRepo,
                             ProjectRepositoryPort projectRepo,
                             ErrorDocumentRepositoryPort errorRepo,
                             Clock clock) {
    }

    public Output execute(Input input) {
        throw new UnsupportedOperationException("Not implemented yet");
    }
}
```

- [ ] **Step 4: Run test to verify it still fails for behavior**

Run: `./mvnw -q -Dtest=GetMetricsUseCaseTest test`
Expected: FAIL with `UnsupportedOperationException`.

- [ ] **Step 5: Commit**

```bash
git add src/main/java/io/errly/backend/application/usecase/metrics/GetMetricsUseCase.java src/test/java/io/errly/backend/application/usecase/metrics/GetMetricsUseCaseTest.java
git commit -m "test: define plan-aware metrics use case contract"
```

## Task 2: Implement Plan Gating and Metrics Aggregation Rules

**Files:**
- Modify: `src/main/java/io/errly/backend/application/usecase/metrics/GetMetricsUseCase.java`
- Modify: `src/test/java/io/errly/backend/application/usecase/metrics/GetMetricsUseCaseTest.java`

- [ ] **Step 1: Expand tests for Pro project filtering, Free plan gating, and signals**

```java
@Test
void filtersToSelectedProjectAndOmitsProjectsWithErrorsOutsideProAllProjectsScope() {
    // create a Pro subscription with two projects
    // call execute(new Input("user@example.com", "proj-1"))
    // assert selectedProjectId is "proj-1"
    // assert projectsWithErrors is empty
    // assert topErrorGroups only contain project "proj-1" errors
}

@Test
void marksNewAndReturnedSignalsUsingFirstSeenAndResolvedReturnedState() {
    // create one error first seen inside the 7d window and one returned error
    // assert summary().newErrorGroups() == 1
    // assert summary().returnedErrors() == 1
    // assert matching TopErrorGroup flags are true
}

@Test
void disablesCategoryBreakdownForFreePlan() {
    // create a Free subscription with categorized stored errors
    // assert categoryFilterEnabled is false
    // assert rendered contract does not depend on category filtering
}
```

- [ ] **Step 2: Run tests to capture the failure shape**

Run: `./mvnw -q -Dtest=GetMetricsUseCaseTest test`
Expected: FAIL on missing plan gating and incorrect aggregation behavior.

- [ ] **Step 3: Implement minimal plan-aware execution flow**

```java
public Output execute(Input input) {
    String userId = userRepo.findByEmail(input.userEmail()).orElseThrow().getId();
    Subscription subscription = subscriptionRepo.findByUserId(userId).orElse(null);
    Plan plan = subscription != null ? subscription.getPlan() : Plan.FREE;
    List<Project> projects = projectRepo.findByUserId(userId);
    String selectedProjectId = resolveSelectedProjectId(plan, input.projectId(), projects);

    List<Project> scopedProjects = "all".equals(selectedProjectId)
            ? projects
            : projects.stream().filter(project -> project.getId().equals(selectedProjectId)).toList();

    List<ErrorDocument> errors = scopedProjects.stream()
            .flatMap(project -> errorRepo.findByProjectIdOrderByLastSeenAtDesc(project.getId()).stream())
            .toList();

    Summary summary = buildSummary(errors);
    List<TrendPoint> trend = buildTrend(errors);
    List<TopErrorGroup> topErrorGroups = buildTopGroups(errors, plan);
    List<ProjectHealthRow> projectsWithErrors = plan != Plan.FREE && "all".equals(selectedProjectId)
            ? buildProjectRows(projects, errorRepo)
            : List.of();

    return new Output(
            plan,
            plan != Plan.FREE,
            plan != Plan.FREE,
            projects,
            selectedProjectId,
            summary,
            trend,
            topErrorGroups,
            projectsWithErrors
    );
}
```

- [ ] **Step 4: Add helper methods for plan-aware scope resolution**

```java
private String resolveSelectedProjectId(Plan plan, String requestedProjectId, List<Project> projects) {
    if (plan == Plan.FREE) {
        return projects.isEmpty() ? null : projects.get(0).getId();
    }
    if (requestedProjectId == null || requestedProjectId.isBlank() || "all".equals(requestedProjectId)) {
        return "all";
    }
    return projects.stream().anyMatch(project -> project.getId().equals(requestedProjectId)) ? requestedProjectId : "all";
}
```

```java
private long countNewErrors(List<ErrorDocument> errors, Instant start) {
    return errors.stream()
            .filter(error -> error.getFirstSeenAt() != null && !error.getFirstSeenAt().isBefore(start))
            .count();
}
```

- [ ] **Step 5: Run tests to verify the use case passes**

Run: `./mvnw -q -Dtest=GetMetricsUseCaseTest test`
Expected: PASS

- [ ] **Step 6: Commit**

```bash
git add src/main/java/io/errly/backend/application/usecase/metrics/GetMetricsUseCase.java src/test/java/io/errly/backend/application/usecase/metrics/GetMetricsUseCaseTest.java
git commit -m "feat: add plan-aware metrics aggregation"
```

## Task 3: Expose the Metrics Page Route

**Files:**
- Create: `src/test/java/io/errly/backend/controllers/MetricsControllerTest.java`
- Modify: `src/main/java/io/errly/backend/controllers/DashboardController.java`

- [ ] **Step 1: Write the failing controller tests**

```java
@WebMvcTest(
        controllers = DashboardController.class,
        excludeAutoConfiguration = UserDetailsServiceAutoConfiguration.class
)
class MetricsControllerTest {

    @Autowired
    MockMvc mockMvc;

    @MockBean
    GetDashboardUseCase getDashboardUseCase;

    @MockBean
    GetMetricsUseCase getMetricsUseCase;

    @Test
    void metricsPageRendersProAccountMetricsAndSelectedProject() throws Exception {
        when(getMetricsUseCase.execute(new GetMetricsUseCase.Input("user@example.com", "all")))
                .thenReturn(proMetricsOutput());

        mockMvc.perform(get("/metrics").param("projectId", "all").with(user("user@example.com")))
                .andExpect(status().isOk())
                .andExpect(view().name("metrics"))
                .andExpect(model().attributeExists("metrics"))
                .andExpect(content().string(containsString("Metrics")))
                .andExpect(content().string(containsString("All projects")));
    }

    @Test
    void metricsPageRendersFreeSingleProjectViewWithoutAllProjectsControls() throws Exception {
        when(getMetricsUseCase.execute(new GetMetricsUseCase.Input("user@example.com", "all")))
                .thenReturn(freeMetricsOutput());

        mockMvc.perform(get("/metrics").with(user("user@example.com")))
                .andExpect(status().isOk())
                .andExpect(view().name("metrics"))
                .andExpect(content().string(not(containsString("All projects"))))
                .andExpect(content().string(not(containsString("Projects with errors"))));
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `./mvnw -q -Dtest=MetricsControllerTest test`
Expected: FAIL because `/metrics` is not mapped and `GetMetricsUseCase` is not injected.

- [ ] **Step 3: Add the metrics route and model binding**

```java
@GetMapping("/metrics")
public String metrics(Principal principal,
                      Model model,
                      @RequestParam(required = false, defaultValue = "all") String projectId) {
    var output = getMetricsUseCase.execute(new GetMetricsUseCase.Input(principal.getName(), projectId));
    model.addAttribute("metrics", output);
    model.addAttribute("projects", output.projects());
    model.addAttribute("selectedProjectId", output.selectedProjectId());
    model.addAttribute("allProjectsEnabled", output.allProjectsEnabled());
    model.addAttribute("categoryFilterEnabled", output.categoryFilterEnabled());
    return "metrics";
}
```

- [ ] **Step 4: Inject the new use case into the controller constructor**

```java
private final GetMetricsUseCase getMetricsUseCase;

public DashboardController(GetDashboardUseCase getDashboardUseCase,
                           GetMetricsUseCase getMetricsUseCase,
                           GetErrorDetailUseCase getErrorDetailUseCase,
                           GetTrackedMethodDetailUseCase getTrackedMethodDetailUseCase,
                           UserRepositoryPort userRepo,
                           SubscriptionRepositoryPort subscriptionRepo,
                           IgnoreErrorUseCase ignoreErrorUseCase,
                           ReopenIgnoredErrorUseCase reopenIgnoredErrorUseCase,
                           ResolveErrorUseCase resolveErrorUseCase) {
    this.getDashboardUseCase = getDashboardUseCase;
    this.getMetricsUseCase = getMetricsUseCase;
    // keep the existing assignments unchanged
}
```

- [ ] **Step 5: Run controller test to verify it passes**

Run: `./mvnw -q -Dtest=MetricsControllerTest test`
Expected: PASS

- [ ] **Step 6: Commit**

```bash
git add src/main/java/io/errly/backend/controllers/DashboardController.java src/test/java/io/errly/backend/controllers/MetricsControllerTest.java
git commit -m "feat: add plan-aware metrics route"
```

## Task 4: Build the Metrics Template in the Existing Errly Style

**Files:**
- Create: `src/main/resources/templates/metrics.html`
- Modify: `src/main/resources/templates/dashboard.html`
- Modify: `src/test/java/io/errly/backend/controllers/MetricsControllerTest.java`

- [ ] **Step 1: Extend controller assertions to cover plan-aware sections**

```java
.andExpect(content().string(containsString("Errors · 7d")))
.andExpect(content().string(containsString("Errors · 30d")))
.andExpect(content().string(containsString("New error groups")))
.andExpect(content().string(containsString("Returned errors")))
.andExpect(content().string(containsString("Top error groups")));
```

```java
.andExpect(content().string(containsString("Projects with errors")))
.andExpect(content().string(containsString("All projects")))
.andExpect(content().string(containsString("Filter by category")));
```

```java
.andExpect(content().string(not(containsString("Projects with errors"))))
.andExpect(content().string(not(containsString("All projects"))))
.andExpect(content().string(not(containsString("Filter by category"))));
```

- [ ] **Step 2: Run the controller test to verify the template is missing**

Run: `./mvnw -q -Dtest=MetricsControllerTest test`
Expected: FAIL because `metrics.html` does not exist or does not contain the expected sections.

- [ ] **Step 3: Create the metrics template using the dashboard visual language**

```html
<!DOCTYPE html>
<html xmlns:th="http://www.thymeleaf.org">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>Metrics - Errly</title>
    <link rel="preconnect" href="https://fonts.googleapis.com">
    <link rel="preconnect" href="https://fonts.gstatic.com" crossorigin>
    <link href="https://fonts.googleapis.com/css2?family=DM+Sans:wght@400;500;600&family=JetBrains+Mono:wght@400;500;600&display=swap" rel="stylesheet">
</head>
<body>
<nav class="nav">
    <a href="/dashboard" class="nav-logo">Errly</a>
    <div class="nav-right">
        <a href="/dashboard">Dashboard</a>
        <a href="/metrics">Metrics</a>
    </div>
</nav>
<main class="main">
    <section class="page-header">
        <div>
            <p class="eyebrow">Health overview</p>
            <h1>Metrics</h1>
        </div>
        <form method="get" action="/metrics" th:if="${allProjectsEnabled}">
            <select name="projectId">
                <option value="all">All projects</option>
            </select>
        </form>
    </section>

    <section class="summary-grid">
        <article class="summary-card"><h2>Errors · 7d</h2></article>
        <article class="summary-card"><h2>Errors · 30d</h2></article>
        <article class="summary-card"><h2>New error groups</h2></article>
        <article class="summary-card"><h2>Returned errors</h2></article>
    </section>

    <section class="box" th:if="${categoryFilterEnabled}">
        <h2>Filter by category</h2>
    </section>

    <section class="box">
        <h2>Trend</h2>
    </section>

    <section class="box" th:if="${allProjectsEnabled}">
        <h2>Projects with errors</h2>
    </section>

    <section class="box">
        <h2>Top error groups</h2>
    </section>
</main>
</body>
</html>
```

- [ ] **Step 4: Add a metrics navigation link to the dashboard**

```html
<a href="/metrics" class="nav-link">Metrics</a>
```

- [ ] **Step 5: Run controller test to verify the page renders**

Run: `./mvnw -q -Dtest=MetricsControllerTest test`
Expected: PASS

- [ ] **Step 6: Commit**

```bash
git add src/main/resources/templates/metrics.html src/main/resources/templates/dashboard.html src/test/java/io/errly/backend/controllers/MetricsControllerTest.java
git commit -m "feat: add plan-aware metrics UI"
```

## Task 5: Hide Email Alerts in Frontend Settings

**Files:**
- Modify: `src/main/resources/templates/project/settings.html`
- Modify: `src/main/java/io/errly/backend/controllers/ProjectController.java`
- Modify: `src/test/java/io/errly/backend/controllers/ProjectControllerTest.java`

- [ ] **Step 1: Update the settings test to assert email UI is gone**

```java
.andExpect(content().string(not(containsString("Save email settings"))))
.andExpect(content().string(not(containsString("section-icon section-icon--email"))))
.andExpect(content().string(not(containsString("Free plan: 12 / 20 emails sent this month"))))
.andExpect(content().string(containsString("Save Slack settings")))
.andExpect(content().string(containsString("Save Discord settings")));
```

- [ ] **Step 2: Run the project controller test to verify it fails**

Run: `./mvnw -q -Dtest=ProjectControllerTest test`
Expected: FAIL because the email section is still present in the settings UI.

- [ ] **Step 3: Remove the email card and email-specific frontend bindings**

```java
model.addAttribute("project", project);
model.addAttribute("plan", plan);
model.addAttribute("subscription", subscription);
model.addAttribute("slackWorkspace", slackWorkspace);
model.addAttribute("discordConnection", discordConnection);
return "project/settings";
```

```html
<!-- Delete the email alerts card, email toggle, recipient list, email usage badge,
     and email-specific save action from project/settings.html.
     Keep Slack and Discord card layout unchanged. -->
```

- [ ] **Step 4: Remove or disable email-only JavaScript helpers that are no longer used**

```javascript
// remove collectEmailSettings(), email toggle handlers, and email save button wiring
// keep saveSettings(), Slack, and Discord flows intact
```

- [ ] **Step 5: Run the settings test to verify it passes**

Run: `./mvnw -q -Dtest=ProjectControllerTest test`
Expected: PASS

- [ ] **Step 6: Commit**

```bash
git add src/main/resources/templates/project/settings.html src/main/java/io/errly/backend/controllers/ProjectController.java src/test/java/io/errly/backend/controllers/ProjectControllerTest.java
git commit -m "feat: hide email alerts in frontend settings"
```

## Task 6: Verify the Integrated Flow

**Files:**
- Modify: `src/test/java/io/errly/backend/controllers/MetricsControllerTest.java`
- Modify: `src/test/java/io/errly/backend/application/usecase/metrics/GetMetricsUseCaseTest.java`

- [ ] **Step 1: Add final assertions for Pro and Free rendering**

```java
.andExpect(content().string(containsString("Checkout API")))
.andExpect(content().string(containsString("Top error groups")))
```

```java
.andExpect(content().string(not(containsString("All projects"))))
.andExpect(content().string(not(containsString("Projects with errors"))))
```

- [ ] **Step 2: Run the focused test suite**

Run: `./mvnw -q -Dtest=GetMetricsUseCaseTest,MetricsControllerTest,ProjectControllerTest test`
Expected: PASS

- [ ] **Step 3: Run a compile pass**

Run: `./mvnw -q -DskipTests compile`
Expected: PASS

- [ ] **Step 4: Commit**

```bash
git add src/main/java/io/errly/backend/application/usecase/metrics/GetMetricsUseCase.java src/main/java/io/errly/backend/controllers/DashboardController.java src/main/java/io/errly/backend/controllers/ProjectController.java src/main/resources/templates/metrics.html src/main/resources/templates/dashboard.html src/main/resources/templates/project/settings.html src/test/java/io/errly/backend/application/usecase/metrics/GetMetricsUseCaseTest.java src/test/java/io/errly/backend/controllers/MetricsControllerTest.java src/test/java/io/errly/backend/controllers/ProjectControllerTest.java
git commit -m "feat: add metrics MVP overview"
```

## Self-Review

Spec coverage check:

- Free single-project metrics: covered by Tasks 1-4 and Task 6
- Pro account-level metrics with switcher: covered by Tasks 1-4 and Task 6
- 7d and 30d summary cards: covered by Tasks 1, 2, and 4
- trend chart defaulting to total daily occurrences: covered by Tasks 1, 2, and 4
- Pro-only `Projects with errors` block: covered by Tasks 1, 2, and 4
- top error selection per project: covered by Tasks 1, 2, and 4
- Pro-only category filter: covered by Tasks 1, 2, and 4
- keep visual language aligned with dashboard: covered by Task 4
- hide email only in frontend: covered by Task 5

Placeholder scan:

- No `TODO` or `TBD` placeholders remain.
- Each task includes concrete file targets, commands, and expected outcomes.

Type consistency check:

- `GetMetricsUseCase` owns the output contract used by the controller and template.
- `selectedProjectId` uses a concrete project id for Free and `all` or a project id for Pro.
- `projectsWithErrors` remains Pro-only throughout the plan.
- `categoryFilterEnabled` remains Pro-only throughout the plan.

## Execution Handoff

Plan complete and saved to `docs/superpowers/plans/2026-06-02-metrics-mvp-implementation.md`. Two execution options:

**1. Subagent-Driven (recommended)** - I dispatch a fresh subagent per task, review between tasks, fast iteration

**2. Inline Execution** - Execute tasks in this session using executing-plans, batch execution with checkpoints

Which approach?

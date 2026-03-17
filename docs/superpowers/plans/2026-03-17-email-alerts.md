# Email Alerts Implementation Plan

> **For agentic workers:** REQUIRED: Use superpowers:subagent-driven-development (if subagents available) or superpowers:executing-plans to implement this plan. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add opt-in email alerting to the error-tracker backend — notifying project owners on new errors and spikes.

**Architecture:** `ErrorIngestionService` calls `AlertService` after saving an error. `AlertService` loads the project, checks cooldowns and rate limits, then delegates to `EmailService` which renders a Thymeleaf template and sends via `JavaMailSender`. Settings are stored on the `Project` entity and managed via a new `ProjectAlertController`.

**Tech Stack:** Spring Boot, spring-boot-starter-mail, JavaMailSender, Thymeleaf (existing), JPA @ElementCollection, MongoDB (ErrorDocument), Mockito (tests)

---

## File Map

| Action | File |
|--------|------|
| Modify | `error-tracker-backend/pom.xml` |
| Modify | `src/main/resources/application.yml` |
| Modify | `src/main/java/io/errortracker/backend/domain/Project.java` |
| Modify | `src/main/java/io/errortracker/backend/domain/ErrorDocument.java` |
| Modify | `src/main/java/io/errortracker/backend/service/ErrorIngestionService.java` |
| Modify | `src/main/java/io/errortracker/backend/web/ProjectController.java` |
| Create | `src/main/java/io/errortracker/backend/service/AlertRateLimiter.java` |
| Create | `src/main/java/io/errortracker/backend/service/AlertService.java` |
| Create | `src/main/java/io/errortracker/backend/service/EmailService.java` |
| Create | `src/main/java/io/errortracker/backend/web/ProjectAlertController.java` |
| Create | `src/main/java/io/errortracker/backend/web/UpdateAlertSettingsRequest.java` |
| Create | `src/main/resources/templates/project/settings.html` |
| Create | `src/main/resources/templates/email/alert.html` |
| Create | `src/test/java/io/errortracker/backend/service/AlertRateLimiterTest.java` |
| Create | `src/test/java/io/errortracker/backend/service/AlertServiceTest.java` |
| Create | `src/test/java/io/errortracker/backend/web/ProjectAlertControllerTest.java` |

All paths relative to `error-tracker-backend/`.

---

## Chunk 1: Foundation — dependency, config, data model

### Task 1: Add spring-boot-starter-mail dependency

**Files:**
- Modify: `error-tracker-backend/pom.xml`

- [ ] Add the dependency inside the `<dependencies>` block:

```xml
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-mail</artifactId>
</dependency>
```

- [ ] Verify the project compiles:

```bash
cd error-tracker-backend && mvn compile -q
```

Expected: BUILD SUCCESS

- [ ] Commit:

```bash
git add error-tracker-backend/pom.xml
git commit -m "Add spring-boot-starter-mail dependency"
```

---

### Task 2: Add mail and base-url configuration

**Files:**
- Modify: `error-tracker-backend/src/main/resources/application.yml`

- [ ] Append to `application.yml`:

```yaml
spring:
  mail:
    host: smtp.gmail.com
    port: 587
    username: alerts@example.com
    password: secret
    properties:
      mail.smtp.auth: true
      mail.smtp.starttls.enable: true

app:
  base-url: http://localhost:8080
```

Note: credentials here are placeholders. The operator replaces them with real values before deploying.

- [ ] Commit:

```bash
git add error-tracker-backend/src/main/resources/application.yml
git commit -m "Add mail and base-url configuration"
```

---

### Task 3: Add alert fields to Project entity

**Files:**
- Modify: `src/main/java/io/errortracker/backend/domain/Project.java`

- [ ] Add imports at the top of the file:

```java
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.JoinColumn;
import java.util.ArrayList;
import java.util.List;
```

Note: `@Size(max = 5)` is enforced only on the DTO `UpdateAlertSettingsRequest`, not on the entity field.

- [ ] Add fields inside the class, after `createdAt`:

```java
private boolean alertEmailsEnabled = false;

@ElementCollection
@CollectionTable(name = "project_alert_emails", joinColumns = @JoinColumn(name = "project_id"))
@Column(name = "email")
private List<String> alertEmails = new ArrayList<>();
```

- [ ] Add getters and setters at the end of the class:

```java
public boolean isAlertEmailsEnabled() { return alertEmailsEnabled; }
public void setAlertEmailsEnabled(boolean alertEmailsEnabled) { this.alertEmailsEnabled = alertEmailsEnabled; }
public List<String> getAlertEmails() { return alertEmails; }
public void setAlertEmails(List<String> alertEmails) { this.alertEmails = alertEmails; }
```

- [ ] Verify the project compiles:

```bash
cd error-tracker-backend && mvn compile -q
```

Expected: BUILD SUCCESS. Hibernate's `ddl-auto: update` will create the `project_alert_emails` table automatically on next startup — no manual migration needed.

- [ ] Commit:

```bash
git add error-tracker-backend/src/main/java/io/errortracker/backend/domain/Project.java
git commit -m "Add alert email fields to Project entity"
```

---

### Task 4: Add lastSpikeAlertAt to ErrorDocument

**Files:**
- Modify: `src/main/java/io/errortracker/backend/domain/ErrorDocument.java`

- [ ] Add field after `bodyPatternAnalysis`:

```java
private Instant lastSpikeAlertAt;
```

- [ ] Add getter and setter:

```java
public Instant getLastSpikeAlertAt() { return lastSpikeAlertAt; }
public void setLastSpikeAlertAt(Instant lastSpikeAlertAt) { this.lastSpikeAlertAt = lastSpikeAlertAt; }
```

- [ ] Commit:

```bash
git add error-tracker-backend/src/main/java/io/errortracker/backend/domain/ErrorDocument.java
git commit -m "Add lastSpikeAlertAt field to ErrorDocument"
```

---

## Chunk 2: Alert logic — AlertRateLimiter and AlertService

### Task 5: Write failing tests for AlertRateLimiter

**Files:**
- Create: `src/test/java/io/errortracker/backend/service/AlertRateLimiterTest.java`

- [ ] Create the test file:

```java
package io.errortracker.backend.service;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class AlertRateLimiterTest {

    AlertRateLimiter limiter = new AlertRateLimiter();

    @Test
    void allowsFirstEmail() {
        assertThat(limiter.tryAcquire("proj-1")).isTrue();
    }

    @Test
    void allowsUpToTenEmailsPerProject() {
        for (int i = 0; i < 10; i++) {
            assertThat(limiter.tryAcquire("proj-2")).isTrue();
        }
        assertThat(limiter.tryAcquire("proj-2")).isFalse();
    }

    @Test
    void differentProjectsHaveIndependentLimits() {
        for (int i = 0; i < 10; i++) {
            limiter.tryAcquire("proj-3");
        }
        assertThat(limiter.tryAcquire("proj-4")).isTrue();
    }
}
```

- [ ] Run to confirm it fails (class doesn't exist yet):

```bash
cd error-tracker-backend && mvn test -pl . -Dtest=AlertRateLimiterTest -q 2>&1 | tail -5
```

Expected: compilation error — `AlertRateLimiter` not found.

---

### Task 6: Implement AlertRateLimiter

**Files:**
- Create: `src/main/java/io/errortracker/backend/service/AlertRateLimiter.java`

- [ ] Create the class:

```java
package io.errortracker.backend.service;

import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class AlertRateLimiter {

    private static final int MAX_PER_HOUR = 10;

    private record Bucket(int count, Instant windowStart) {}

    private final Map<String, Bucket> buckets = new ConcurrentHashMap<>();

    public boolean tryAcquire(String projectId) {
        Instant now = Instant.now();
        Bucket bucket = buckets.get(projectId);

        if (bucket == null || now.isAfter(bucket.windowStart().plusSeconds(3600))) {
            buckets.put(projectId, new Bucket(1, now));
            return true;
        }

        if (bucket.count() >= MAX_PER_HOUR) {
            return false;
        }

        buckets.put(projectId, new Bucket(bucket.count() + 1, bucket.windowStart()));
        return true;
    }
}
```

- [ ] Run tests:

```bash
cd error-tracker-backend && mvn test -Dtest=AlertRateLimiterTest -q 2>&1 | tail -5
```

Expected: BUILD SUCCESS, 3 tests passed.

- [ ] Commit:

```bash
git add error-tracker-backend/src/main/java/io/errortracker/backend/service/AlertRateLimiter.java \
        error-tracker-backend/src/test/java/io/errortracker/backend/service/AlertRateLimiterTest.java
git commit -m "Add AlertRateLimiter with per-project hourly cap"
```

---

### Task 7: Write failing tests for AlertService

**Files:**
- Create: `src/test/java/io/errortracker/backend/service/AlertServiceTest.java`

- [ ] Create the test file:

```java
package io.errortracker.backend.service;

import io.errortracker.backend.domain.ErrorDocument;
import io.errortracker.backend.domain.Project;
import io.errortracker.backend.repository.ErrorDocumentRepository;
import io.errortracker.backend.repository.ProjectRepository;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.mockito.Mockito.*;

class AlertServiceTest {

    ProjectRepository projectRepo = mock(ProjectRepository.class);
    EmailService emailService = mock(EmailService.class);
    AlertRateLimiter rateLimiter = mock(AlertRateLimiter.class);
    ErrorDocumentRepository errorRepo = mock(ErrorDocumentRepository.class);

    AlertService alertService = new AlertService(projectRepo, emailService, rateLimiter, errorRepo);

    @Test
    void onNewError_sendsEmailWhenAlertsEnabled() {
        Project project = projectWithAlerts("proj-1", List.of("dev@example.com"));
        when(projectRepo.findById("proj-1")).thenReturn(Optional.of(project));
        when(rateLimiter.tryAcquire("proj-1")).thenReturn(true);

        ErrorDocument error = new ErrorDocument();
        alertService.onNewError("proj-1", error);

        verify(emailService).sendNewErrorAlert(project, error);
    }

    @Test
    void onNewError_doesNotSendWhenAlertsDisabled() {
        Project project = new Project();
        project.setAlertEmailsEnabled(false);
        when(projectRepo.findById("proj-1")).thenReturn(Optional.of(project));

        alertService.onNewError("proj-1", new ErrorDocument());

        verifyNoInteractions(emailService);
    }

    @Test
    void onNewError_doesNotSendWhenRateLimitExceeded() {
        Project project = projectWithAlerts("proj-1", List.of("dev@example.com"));
        when(projectRepo.findById("proj-1")).thenReturn(Optional.of(project));
        when(rateLimiter.tryAcquire("proj-1")).thenReturn(false);

        alertService.onNewError("proj-1", new ErrorDocument());

        verifyNoInteractions(emailService);
    }

    @Test
    void onSpike_sendsEmailWhenNoPreviousAlert() {
        Project project = projectWithAlerts("proj-1", List.of("dev@example.com"));
        when(projectRepo.findById("proj-1")).thenReturn(Optional.of(project));
        when(rateLimiter.tryAcquire("proj-1")).thenReturn(true);

        ErrorDocument error = new ErrorDocument(); // lastSpikeAlertAt == null
        error.setId("err-1");
        alertService.onSpike("proj-1", error);

        verify(emailService).sendSpikeAlert(project, error);
        verify(errorRepo).save(error);
    }

    @Test
    void onSpike_doesNotSendWithinCooldown() {
        Project project = projectWithAlerts("proj-1", List.of("dev@example.com"));
        when(projectRepo.findById("proj-1")).thenReturn(Optional.of(project));

        ErrorDocument error = new ErrorDocument();
        error.setLastSpikeAlertAt(Instant.now().minusSeconds(60)); // 1 minute ago, within 30min cooldown
        alertService.onSpike("proj-1", error);

        verifyNoInteractions(emailService);
    }

    @Test
    void onSpike_sendsAfterCooldownExpired() {
        Project project = projectWithAlerts("proj-1", List.of("dev@example.com"));
        when(projectRepo.findById("proj-1")).thenReturn(Optional.of(project));
        when(rateLimiter.tryAcquire("proj-1")).thenReturn(true);

        ErrorDocument error = new ErrorDocument();
        error.setId("err-1");
        error.setLastSpikeAlertAt(Instant.now().minusSeconds(1900)); // 31+ minutes ago
        alertService.onSpike("proj-1", error);

        verify(emailService).sendSpikeAlert(project, error);
        verify(errorRepo).save(error);
    }

    private Project projectWithAlerts(String id, List<String> emails) {
        Project p = new Project();
        p.setAlertEmailsEnabled(true);
        p.setAlertEmails(emails);
        return p;
    }
}
```

- [ ] Run to confirm it fails:

```bash
cd error-tracker-backend && mvn test -Dtest=AlertServiceTest -q 2>&1 | tail -5
```

Expected: compilation error — `AlertService` and `EmailService` not found.

---

### Task 8: Implement AlertService

**Files:**
- Create: `src/main/java/io/errortracker/backend/service/AlertService.java`

- [ ] Create the class:

```java
package io.errortracker.backend.service;

import io.errortracker.backend.domain.ErrorDocument;
import io.errortracker.backend.domain.Project;
import io.errortracker.backend.repository.ErrorDocumentRepository;
import io.errortracker.backend.repository.ProjectRepository;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;

@Service
public class AlertService {

    private static final Duration SPIKE_COOLDOWN = Duration.ofMinutes(30);

    private final ProjectRepository projectRepo;
    private final EmailService emailService;
    private final AlertRateLimiter rateLimiter;
    private final ErrorDocumentRepository errorRepo;

    public AlertService(ProjectRepository projectRepo, EmailService emailService,
                        AlertRateLimiter rateLimiter, ErrorDocumentRepository errorRepo) {
        this.projectRepo = projectRepo;
        this.emailService = emailService;
        this.rateLimiter = rateLimiter;
        this.errorRepo = errorRepo;
    }

    public void onNewError(String projectId, ErrorDocument error) {
        Project project = projectRepo.findById(projectId).orElse(null);
        if (project == null || !project.isAlertEmailsEnabled() || project.getAlertEmails().isEmpty()) return;
        if (!rateLimiter.tryAcquire(projectId)) return;
        emailService.sendNewErrorAlert(project, error);
    }

    public void onSpike(String projectId, ErrorDocument error) {
        Project project = projectRepo.findById(projectId).orElse(null);
        if (project == null || !project.isAlertEmailsEnabled() || project.getAlertEmails().isEmpty()) return;

        Instant lastAlert = error.getLastSpikeAlertAt();
        if (lastAlert != null && Duration.between(lastAlert, Instant.now()).compareTo(SPIKE_COOLDOWN) < 0) return;

        if (!rateLimiter.tryAcquire(projectId)) return;

        emailService.sendSpikeAlert(project, error);
        error.setLastSpikeAlertAt(Instant.now());
        errorRepo.save(error);
    }
}
```

- [ ] Create a stub `EmailService` so tests compile (will be replaced in Task 10):

```java
package io.errortracker.backend.service;

import io.errortracker.backend.domain.ErrorDocument;
import io.errortracker.backend.domain.Project;
import org.springframework.stereotype.Service;

@Service
public class EmailService {
    public void sendNewErrorAlert(Project project, ErrorDocument error) {}
    public void sendSpikeAlert(Project project, ErrorDocument error) {}
}
```

Save to: `src/main/java/io/errortracker/backend/service/EmailService.java`

- [ ] Run tests:

```bash
cd error-tracker-backend && mvn test -Dtest=AlertServiceTest -q 2>&1 | tail -5
```

Expected: BUILD SUCCESS, 6 tests passed.

- [ ] Commit:

```bash
git add error-tracker-backend/src/main/java/io/errortracker/backend/service/AlertService.java \
        error-tracker-backend/src/main/java/io/errortracker/backend/service/EmailService.java \
        error-tracker-backend/src/test/java/io/errortracker/backend/service/AlertServiceTest.java
git commit -m "Add AlertService with new-error and spike alert logic"
```

---

### Task 9: Wire AlertService into ErrorIngestionService

**Files:**
- Modify: `src/main/java/io/errortracker/backend/service/ErrorIngestionService.java`

- [ ] Add `AlertService` field and constructor parameter:

```java
private final AlertService alertService;

public ErrorIngestionService(
        ErrorDocumentRepository repo,
        LlmService llmService,
        MongoTemplate mongoTemplate,
        @Qualifier("errorTrackerTaskExecutor") TaskExecutor taskExecutor,
        AlertService alertService) {
    this.repo = repo;
    this.llmService = llmService;
    this.mongoTemplate = mongoTemplate;
    this.taskExecutor = taskExecutor;
    this.alertService = alertService;
}
```

- [ ] In the new-document path, the last two lines currently are:

```java
saved.setAnalysis(analysis);
return repo.save(saved);
```

Replace them with (split return so alert fires after save):

```java
saved.setAnalysis(analysis);
ErrorDocument finalSaved = repo.save(saved);
alertService.onNewError(projectId, finalSaved);
return finalSaved;
```

- [ ] In the existing-error path, the current sequence is:

```java
updateRecentHits(doc);
if (payload.containsKey("request")) { ... }
repo.save(doc);
```

Add the spike check **after** `repo.save(doc)` so `recentHits` is already persisted:

```java
repo.save(doc);
if (doc.getRecentHits() >= 5) {
    alertService.onSpike(projectId, doc);
}
```

- [ ] Update `ErrorIngestionServiceTest` — the constructor call needs `AlertService`:

In `ErrorIngestionServiceTest.java`, change:
```java
ErrorIngestionService service = new ErrorIngestionService(repo, llm, mongoTemplate, taskExecutor);
```
to:
```java
AlertService alertService = mock(AlertService.class);
ErrorIngestionService service = new ErrorIngestionService(repo, llm, mongoTemplate, taskExecutor, alertService);
```

- [ ] Run all service tests:

```bash
cd error-tracker-backend && mvn test -Dtest="ErrorIngestionServiceTest,AlertServiceTest,AlertRateLimiterTest" -q 2>&1 | tail -5
```

Expected: BUILD SUCCESS, all tests passed.

- [ ] Commit:

```bash
git add error-tracker-backend/src/main/java/io/errortracker/backend/service/ErrorIngestionService.java \
        error-tracker-backend/src/test/java/io/errortracker/backend/service/ErrorIngestionServiceTest.java
git commit -m "Wire AlertService into ErrorIngestionService"
```

---

## Chunk 3: Email sending and templates

### Task 10: Implement EmailService

**Files:**
- Modify: `src/main/java/io/errortracker/backend/service/EmailService.java`

- [ ] Replace the stub with the real implementation:

```java
package io.errortracker.backend.service;

import io.errortracker.backend.domain.ErrorDocument;
import io.errortracker.backend.domain.Project;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

@Service
public class EmailService {

    private final JavaMailSender mailSender;
    private final TemplateEngine templateEngine;

    @Value("${spring.mail.username}")
    private String from;

    @Value("${app.base-url}")
    private String baseUrl;

    public EmailService(JavaMailSender mailSender, TemplateEngine templateEngine) {
        this.mailSender = mailSender;
        this.templateEngine = templateEngine;
    }

    public void sendNewErrorAlert(Project project, ErrorDocument error) {
        send(project, error, "new-error");
    }

    public void sendSpikeAlert(Project project, ErrorDocument error) {
        send(project, error, "spike");
    }

    private void send(Project project, ErrorDocument error, String alertType) {
        if (project.getAlertEmails().isEmpty()) return;
        try {
            Context ctx = new Context();
            ctx.setVariable("project", project);
            ctx.setVariable("error", error);
            ctx.setVariable("alertType", alertType);
            ctx.setVariable("errorUrl", baseUrl + "/errors/" + error.getId());

            String html = templateEngine.process("email/alert", ctx);
            String subject = alertType.equals("spike")
                ? "[Error Tracker] Spike detectado em " + project.getName()
                : "[Error Tracker] Novo erro em " + project.getName();

            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setFrom(from);
            helper.setTo(project.getAlertEmails().toArray(new String[0]));
            helper.setSubject(subject);
            helper.setText(html, true);
            mailSender.send(message);
        } catch (MessagingException e) {
            throw new RuntimeException("Failed to send alert email", e);
        }
    }
}
```

- [ ] Compile:

```bash
cd error-tracker-backend && mvn compile -q
```

Expected: BUILD SUCCESS.

- [ ] Commit:

```bash
git add error-tracker-backend/src/main/java/io/errortracker/backend/service/EmailService.java
git commit -m "Implement EmailService with Thymeleaf template rendering"
```

---

### Task 11: Create email HTML template

**Files:**
- Create: `src/main/resources/templates/email/alert.html`

- [ ] Create the template:

```html
<!DOCTYPE html>
<html xmlns:th="http://www.thymeleaf.org">
<head>
    <meta charset="UTF-8">
    <style>
        body { font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", sans-serif; background: #f5f5f5; margin: 0; padding: 20px; }
        .container { max-width: 600px; margin: 0 auto; background: #fff; border-radius: 6px; border: 1px solid #e0e0e0; overflow: hidden; }
        .header { background: #cc0000; padding: 20px 24px; }
        .header h1 { color: #fff; margin: 0; font-size: 18px; }
        .badge { display: inline-block; background: rgba(255,255,255,0.2); color: #fff; font-size: 11px; font-weight: 700; padding: 2px 8px; border-radius: 10px; margin-top: 6px; text-transform: uppercase; letter-spacing: 0.5px; }
        .body { padding: 24px; }
        .label { font-size: 11px; color: #999; text-transform: uppercase; letter-spacing: 0.4px; margin-bottom: 4px; }
        .value { font-size: 14px; color: #1a1a1a; margin-bottom: 16px; }
        .location { font-family: monospace; font-size: 13px; background: #f8f8f8; border: 1px solid #ebebeb; border-radius: 4px; padding: 10px 14px; margin-bottom: 16px; }
        .message { font-family: monospace; font-size: 12px; color: #444; background: #fafafa; border-left: 2px solid #e0e0e0; padding: 8px 12px; margin-bottom: 20px; }
        .btn { display: inline-block; background: #cc0000; color: #fff; text-decoration: none; padding: 10px 20px; border-radius: 4px; font-size: 14px; font-weight: 600; }
        .footer { padding: 16px 24px; background: #f8f8f8; border-top: 1px solid #e0e0e0; font-size: 12px; color: #999; }
    </style>
</head>
<body>
<div class="container">
    <div class="header">
        <h1 th:text="${project.name}">Project Name</h1>
        <span class="badge" th:text="${alertType == 'spike'} ? 'Spike detectado' : 'Novo erro'">Novo erro</span>
    </div>
    <div class="body">
        <div class="label">Exceção</div>
        <div class="value" th:text="${error.exceptionClass}">com.example.MyException</div>

        <div class="label">Localização</div>
        <div class="location" th:with="
            fqClass=${error.topClass},
            cls=${fqClass != null ? #strings.substringAfterLast(fqClass, '.') : ''}">
            <span th:text="${cls + '.java'}">MyService.java</span>
            <span style="color:#ccc;padding:0 6px;">→</span>
            <span style="font-weight:600;" th:text="${cls}">MyService</span>
            <span style="color:#ccc;padding:0 6px;">→</span>
            <span style="font-weight:700;" th:text="${error.topMethod + '()'}">myMethod()</span>
            <span style="color:#999;"> — linha </span>
            <span th:text="${error.topLine}">42</span>
        </div>

        <div class="label">Mensagem</div>
        <div class="message" th:text="${error.message}">Error message here</div>

        <a th:href="${errorUrl}" class="btn">Ver detalhes →</a>
    </div>
    <div class="footer">
        Error Tracker · <span th:text="${#temporals.format(#temporals.createNow(), 'yyyy-MM-dd HH:mm')}"></span>
    </div>
</div>
</body>
</html>
```

- [ ] Commit:

```bash
git add error-tracker-backend/src/main/resources/templates/email/alert.html
git commit -m "Add email alert HTML template"
```

---

## Chunk 4: Frontend — settings page and API endpoint

### Task 12: Write failing test for ProjectAlertController

**Files:**
- Create: `src/test/java/io/errortracker/backend/web/ProjectAlertControllerTest.java`

- [ ] Create the test file:

```java
package io.errortracker.backend.web;

import io.errortracker.backend.domain.Project;
import io.errortracker.backend.domain.User;
import io.errortracker.backend.repository.ProjectRepository;
import io.errortracker.backend.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProjectAlertControllerTest {

    ProjectRepository projectRepo = mock(ProjectRepository.class);
    UserRepository userRepo = mock(UserRepository.class);
    ProjectAlertController controller = new ProjectAlertController(projectRepo, userRepo);

    @Test
    void updatesAlertSettingsWhenOwner() {
        User user = new User();
        user.setEmail("owner@example.com");

        Project project = new Project();
        project.setUser(user);

        when(userRepo.findByEmail("owner@example.com")).thenReturn(Optional.of(user));
        when(projectRepo.findById("proj-1")).thenReturn(Optional.of(project));
        when(projectRepo.save(any())).thenAnswer(i -> i.getArgument(0));

        UserDetails userDetails = mock(UserDetails.class);
        when(userDetails.getUsername()).thenReturn("owner@example.com");

        UpdateAlertSettingsRequest req = new UpdateAlertSettingsRequest();
        req.setAlertEmailsEnabled(true);
        req.setAlertEmails(List.of("a@b.com"));

        var response = controller.updateAlertSettings("proj-1", req, userDetails);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        verify(projectRepo).save(project);
        assertThat(project.isAlertEmailsEnabled()).isTrue();
    }

    @Test
    void returns403WhenNotOwner() {
        User owner = new User();
        owner.setEmail("owner@example.com");

        User other = new User();
        other.setEmail("other@example.com");

        Project project = new Project();
        project.setUser(owner);

        when(userRepo.findByEmail("other@example.com")).thenReturn(Optional.of(other));
        when(projectRepo.findById("proj-1")).thenReturn(Optional.of(project));

        UserDetails userDetails = mock(UserDetails.class);
        when(userDetails.getUsername()).thenReturn("other@example.com");

        UpdateAlertSettingsRequest req = new UpdateAlertSettingsRequest();
        req.setAlertEmailsEnabled(true);
        req.setAlertEmails(List.of("x@y.com"));

        var response = controller.updateAlertSettings("proj-1", req, userDetails);

        assertThat(response.getStatusCode().value()).isEqualTo(403);
        verify(projectRepo, never()).save(any());
    }
}
```

- [ ] Run to confirm compilation failure:

```bash
cd error-tracker-backend && mvn test -Dtest=ProjectAlertControllerTest -q 2>&1 | tail -5
```

Expected: compilation error.

---

### Task 13: Implement UpdateAlertSettingsRequest and ProjectAlertController

**Files:**
- Create: `src/main/java/io/errortracker/backend/web/UpdateAlertSettingsRequest.java`
- Create: `src/main/java/io/errortracker/backend/web/ProjectAlertController.java`

- [ ] Create `UpdateAlertSettingsRequest`:

```java
package io.errortracker.backend.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;
import java.util.List;

public class UpdateAlertSettingsRequest {

    private boolean alertEmailsEnabled;

    @Size(max = 5)
    @Valid
    private List<@Email String> alertEmails;

    public boolean isAlertEmailsEnabled() { return alertEmailsEnabled; }
    public void setAlertEmailsEnabled(boolean alertEmailsEnabled) { this.alertEmailsEnabled = alertEmailsEnabled; }
    public List<String> getAlertEmails() { return alertEmails; }
    public void setAlertEmails(List<String> alertEmails) { this.alertEmails = alertEmails; }
}
```

- [ ] Create `ProjectAlertController`:

```java
package io.errortracker.backend.web;

import io.errortracker.backend.domain.Project;
import io.errortracker.backend.domain.User;
import io.errortracker.backend.repository.ProjectRepository;
import io.errortracker.backend.repository.UserRepository;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/projects")
public class ProjectAlertController {

    private final ProjectRepository projectRepo;
    private final UserRepository userRepo;

    public ProjectAlertController(ProjectRepository projectRepo, UserRepository userRepo) {
        this.projectRepo = projectRepo;
        this.userRepo = userRepo;
    }

    @PatchMapping("/{id}/alerts")
    public ResponseEntity<Void> updateAlertSettings(
            @PathVariable String id,
            @RequestBody @Valid UpdateAlertSettingsRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {

        User currentUser = userRepo.findByEmail(userDetails.getUsername()).orElseThrow();
        Project project = projectRepo.findById(id).orElse(null);

        if (project == null) return ResponseEntity.notFound().build();
        if (!project.getUser().getEmail().equals(currentUser.getEmail())) {
            return ResponseEntity.status(403).build();
        }

        project.setAlertEmailsEnabled(request.isAlertEmailsEnabled());
        project.setAlertEmails(request.getAlertEmails() != null ? request.getAlertEmails() : List.of());
        projectRepo.save(project);

        return ResponseEntity.ok().build();
    }
}
```

- [ ] Run tests:

```bash
cd error-tracker-backend && mvn test -Dtest=ProjectAlertControllerTest -q 2>&1 | tail -5
```

Expected: BUILD SUCCESS, 2 tests passed.

- [ ] Commit:

```bash
git add error-tracker-backend/src/main/java/io/errortracker/backend/web/UpdateAlertSettingsRequest.java \
        error-tracker-backend/src/main/java/io/errortracker/backend/web/ProjectAlertController.java \
        error-tracker-backend/src/test/java/io/errortracker/backend/web/ProjectAlertControllerTest.java
git commit -m "Add ProjectAlertController and UpdateAlertSettingsRequest"
```

---

### Task 14: Add settings page to ProjectController and create template

**Files:**
- Modify: `src/main/java/io/errortracker/backend/web/ProjectController.java`
- Create: `src/main/resources/templates/project/settings.html`

- [ ] Add GET handler to `ProjectController`:

```java
@GetMapping("/{id}/settings")
public String settingsPage(@PathVariable String id,
                           @AuthenticationPrincipal UserDetails userDetails,
                           Model model) {
    var user = userRepo.findByEmail(userDetails.getUsername()).orElseThrow();
    var project = projectService.getProjectsForUser(user.getId())
        .stream().filter(p -> p.getId().equals(id)).findFirst().orElse(null);
    if (project == null) return "redirect:/dashboard";
    model.addAttribute("project", project);
    return "project/settings";
}
```

- [ ] Create `templates/project/settings.html`:

```html
<!DOCTYPE html>
<html xmlns:th="http://www.thymeleaf.org">
<head>
    <meta charset="UTF-8">
    <title>Configurações — Error Tracker</title>
    <style>
        body { font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", sans-serif; max-width: 640px; margin: 0 auto; padding: 20px; background: #f5f5f5; color: #1a1a1a; }
        nav { display: flex; gap: 12px; align-items: center; background: #fff; padding: 12px 16px; border-radius: 6px; border: 1px solid #ddd; margin-bottom: 24px; }
        nav a { text-decoration: none; color: #0066cc; font-size: 14px; }
        .card { background: #fff; border: 1px solid #e0e0e0; border-radius: 6px; padding: 24px; margin-bottom: 16px; }
        .section-title { font-size: 12px; font-weight: 600; text-transform: uppercase; letter-spacing: 0.6px; color: #999; margin: 0 0 16px 0; }
        .toggle-row { display: flex; align-items: center; justify-content: space-between; margin-bottom: 20px; }
        .toggle-label { font-size: 15px; font-weight: 500; }
        .toggle-desc { font-size: 13px; color: #666; margin-top: 2px; }
        .email-list { display: flex; flex-direction: column; gap: 8px; margin-bottom: 16px; }
        .email-input { width: 100%; padding: 8px 12px; border: 1px solid #ddd; border-radius: 4px; font-size: 14px; box-sizing: border-box; }
        .add-btn { background: none; border: 1px dashed #ccc; color: #666; padding: 8px; border-radius: 4px; cursor: pointer; font-size: 13px; width: 100%; }
        .add-btn:hover { border-color: #999; color: #333; }
        .save-btn { background: #1a1a1a; color: #fff; border: none; padding: 10px 20px; border-radius: 4px; font-size: 14px; font-weight: 600; cursor: pointer; }
        .save-btn:hover { background: #333; }
        #email-fields { display: none; }
        #email-fields.visible { display: block; }
    </style>
</head>
<body>
    <nav>
        <a href="/dashboard">← Dashboard</a>
        <span style="color:#999;font-size:14px;" th:text="${project.name}"></span>
    </nav>

    <div class="card">
        <p class="section-title">Alertas por Email</p>

        <form id="alert-form">
            <div class="toggle-row">
                <div>
                    <div class="toggle-label">Receber alertas por email</div>
                    <div class="toggle-desc">Notifica quando um novo erro aparecer ou houver spike de ocorrências</div>
                </div>
                <input type="checkbox" id="alerts-toggle"
                       th:checked="${project.alertEmailsEnabled}"
                       style="width:18px;height:18px;cursor:pointer;">
            </div>

            <div id="email-fields" th:classappend="${project.alertEmailsEnabled} ? 'visible' : ''">
                <div class="email-list" id="email-list">
                    <div th:each="email, stat : ${project.alertEmails}">
                        <input class="email-input" type="email" th:value="${email}" placeholder="email@exemplo.com">
                    </div>
                    <div th:if="${#lists.isEmpty(project.alertEmails)}">
                        <input class="email-input" type="email" placeholder="email@exemplo.com">
                    </div>
                </div>
                <button type="button" class="add-btn" id="add-email-btn" style="margin-bottom:16px;">+ Adicionar email</button>
            </div>

            <button type="submit" class="save-btn">Salvar</button>
        </form>
    </div>

    <script th:inline="javascript">
        const projectId = /*[[${project.id}]]*/ '';
        const toggle = document.getElementById('alerts-toggle');
        const emailFields = document.getElementById('email-fields');

        toggle.addEventListener('change', () => {
            emailFields.classList.toggle('visible', toggle.checked);
        });

        document.getElementById('add-email-btn').addEventListener('click', () => {
            const list = document.getElementById('email-list');
            if (list.children.length >= 5) return;
            const div = document.createElement('div');
            div.innerHTML = '<input class="email-input" type="email" placeholder="email@exemplo.com">';
            list.appendChild(div);
        });

        document.getElementById('alert-form').addEventListener('submit', async (e) => {
            e.preventDefault();
            const emails = Array.from(document.querySelectorAll('.email-input'))
                .map(i => i.value.trim()).filter(Boolean);
            const body = { alertEmailsEnabled: toggle.checked, alertEmails: emails };
            const res = await fetch(`/projects/${projectId}/alerts`, {
                method: 'PATCH',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify(body)
            });
            if (res.ok) {
                alert('Configurações salvas!');
            } else {
                alert('Erro ao salvar.');
            }
        });
    </script>
</body>
</html>
```

- [ ] Add a settings link to the dashboard nav. In `templates/dashboard.html`, inside the `<span th:each="p : ${projects}">` block, after the project name link, add:
```html
<a th:if="${p.id == selectedProjectId}"
   th:href="@{/projects/{id}/settings(id=${p.id})}"
   style="font-size:12px;color:#999;text-decoration:none;"
   title="Configurações">⚙</a>
```

- [ ] Compile and run all tests:

```bash
cd error-tracker-backend && mvn test -q 2>&1 | tail -10
```

Expected: BUILD SUCCESS, all tests pass.

- [ ] Commit:

```bash
git add error-tracker-backend/src/main/java/io/errortracker/backend/web/ProjectController.java \
        error-tracker-backend/src/main/resources/templates/project/settings.html \
        error-tracker-backend/src/main/resources/templates/dashboard.html
git commit -m "Add project settings page with email alert configuration"
```

---

### Task 15: Final verification

- [ ] Run the full test suite:

```bash
cd error-tracker-backend && mvn test -q 2>&1 | tail -10
```

Expected: BUILD SUCCESS, zero failures.

- [ ] Start the backend and verify the settings page loads:

```bash
mvn spring-boot:run &
sleep 8
curl -s http://localhost:8080/dashboard -o /dev/null -w "%{http_code}"
```

Expected: `302` (redirect to login — app is running).

- [ ] Commit if any final tweaks were needed, then tag feature complete:

```bash
git commit -m "Email alerts feature complete" --allow-empty
```

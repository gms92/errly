# Email Alerts Design

**Date:** 2026-03-17
**Status:** Approved

## Overview

Add opt-in email alerting to the error-tracker backend. When enabled for a project, the system sends email notifications to a configured list of recipients when a new error is first seen or when an existing error spikes in frequency.

## Goals

- Notify developers proactively without requiring them to check the dashboard
- Avoid email spam via cooldown and global rate limiting
- Zero friction for the user: one toggle + email list per project

## Dependencies

Add to `error-tracker-backend/pom.xml`:

```xml
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-mail</artifactId>
</dependency>
```

## Data Model Changes

### Project (Postgres/JPA)

Two new fields:

```java
private boolean alertEmailsEnabled = false;

@ElementCollection
@CollectionTable(name = "project_alert_emails", joinColumns = @JoinColumn(name = "project_id"))
@Column(name = "email")
@Size(max = 5)
private List<String> alertEmails = new ArrayList<>();
```

Uses `@ElementCollection` producing a join table `project_alert_emails`. Max 5 entries enforced via `@Size(max = 5)` on the controller DTO `UpdateAlertSettingsRequest`:

```java
public class UpdateAlertSettingsRequest {
    private boolean alertEmailsEnabled;

    @Size(max = 5)
    @Valid
    private List<@Email String> alertEmails;
}
```

Validated with `@Valid` in the controller method.

### ErrorDocument (MongoDB)

One new field for spike cooldown tracking (new errors have no cooldown — they are new by definition, so `lastNewErrorAlertAt` is not needed):

```java
private Instant lastSpikeAlertAt; // cooldown: 30min
```

## Alert Triggers

### New Error
- Condition: first time this error is seen (`count == 1` on insert path in `ErrorIngestionService`)
- Cooldown: none — a new `ErrorDocument` is always a first occurrence
- Sends immediately if `alertEmailsEnabled == true` and rate limit not exceeded

### Spike
- Condition: `recentHits >= SPIKE_THRESHOLD` within the last 5 minutes (existing `recentHits` + `recentWindowStart` logic)
- `SPIKE_THRESHOLD = 5` — named constant in `AlertService`
- Cooldown: 30 minutes per error (`lastSpikeAlertAt`)
- Checked on every ingestion of an existing error

### Global Rate Limit
- Max 10 emails per hour per project
- Tracked in-memory in `AlertRateLimiter` as `Map<projectId, RateLimitBucket>` (count + window start)
- Resets after 1-hour window — counter is lost on application restart (acceptable, by design)
- Not distributed-safe; single-instance only

## Email Content

- **Sender:** configured once in `application.yml`
- **Recipients:** `project.alertEmails` list
- **Subject:** `[Error Tracker] New error in <ProjectName>` or `[Error Tracker] Spike detected in <ProjectName>`
- **Body:** Single Thymeleaf HTML template at `templates/email/alert.html`, parameterized with alert type. Contains:
  - Alert type (new error / spike)
  - Project name
  - Exception class
  - Error message
  - Location: `File.java → Class → method() — linha N`
  - Direct link to error detail page (uses `app.base-url` property)
  - Timestamp

## Configuration (`application.yml`)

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

`app.base-url` is injected into `EmailService` via `@Value("${app.base-url}")` and used to build the error detail link.

## Frontend Changes

**GET `/projects/{id}/settings`** — handled by `ProjectController` (extends existing controller). Renders `templates/project/settings.html`.

**PATCH `/projects/{id}/alerts`** — handled by `ProjectAlertController`. Saves alert settings. Ownership check: service layer validates that the authenticated user owns the project before saving. Returns 403 if not owner.

The settings page contains:
- Toggle: "Receber alertas por email"
- When enabled: up to 5 email input fields
- Save button

## Backend Components

| Component | Responsibility |
|-----------|---------------|
| `pom.xml` | Add `spring-boot-starter-mail` |
| `Project` (updated) | `alertEmailsEnabled` + `alertEmails` with `@ElementCollection` |
| `ErrorDocument` (updated) | `lastSpikeAlertAt` for spike cooldown |
| `AlertRateLimiter` | In-memory per-project hourly cap (max 10/h), resets on restart |
| `AlertService` | Decides whether to fire alert; loads `Project` via `ProjectRepository`; enforces cooldowns; delegates to `EmailService`; updates `lastSpikeAlertAt` |
| `EmailService` | Sends email via `JavaMailSender`, renders `templates/email/alert.html` |
| `ProjectAlertController` | PATCH `/projects/{id}/alerts` — validates ownership, saves settings |
| `ProjectController` (updated) | GET `/projects/{id}/settings` |
| `templates/project/settings.html` | Settings page with toggle + email list |
| `templates/email/alert.html` | HTML email template |

## Flow

```
ErrorIngestionService.ingest()
  → new error (count == 1)?
      → AlertService.onNewError(projectId, errorDoc)
  → existing error + spike (recentHits >= 5)?
      → AlertService.onSpike(projectId, errorDoc)

AlertService
  → projectRepository.findById(projectId)
  → alertEmailsEnabled? → check rate limit (AlertRateLimiter)
  → onSpike only: check lastSpikeAlertAt cooldown (30min)
  → EmailService.send(project, errorDoc, alertType)
  → onSpike only: update lastSpikeAlertAt on ErrorDocument
```

## Out of Scope

- Slack / Discord alerts (next iteration)
- Per-user SMTP configuration
- Unsubscribe link in email
- Alert history log
- Distributed rate limiting (Redis)

# Integration Tests for Subscription Features

**Date:** 2026-03-30
**Scope:** End-to-end validation of subscription enforcement, period reset, and dashboard banners

---

## Context

The application uses hexagonal architecture (ports & adapters + use cases). Unit tests already cover all use case logic with mocks. This spec defines integration tests that validate the adapter layer against real databases — the gap unit tests cannot fill.

---

## Goals

- Validate that `EnforceSubscriptionLimitUseCase` correctly persists state to PostgreSQL
- Validate that `ResetSubscriptionPeriodsUseCase` correctly resets period data in PostgreSQL
- Validate that dashboard banner HTML renders correctly based on subscription state

## Out of Scope

- Re-testing use case logic already covered by unit tests
- Email delivery (EmailNotificationPort will be mocked)
- LLM calls (LlmServicePort will be mocked)

---

## Test Infrastructure

### `IntegrationTestBase`

- `@SpringBootTest(webEnvironment = NONE)`
- Testcontainers: PostgreSQL (real), MongoDB (real — required to start Spring context)
- Mocked beans: `EmailNotificationPort`, `LlmServicePort`
- Data isolation: `@BeforeEach` deletes subscription and user rows before each test

### `DashboardBannerTest`

- `@WebMvcTest(DashboardController.class)`
- No Testcontainers needed — `SubscriptionRepository` is mocked
- Spring Security disabled or bypassed with `@WithMockUser`

---

## File Structure

```
errly-backend/src/test/java/io/errly/backend/
├── integration/
│   ├── IntegrationTestBase.java
│   ├── SubscriptionEnforcementIT.java
│   └── SubscriptionResetIT.java
└── controllers/
    └── DashboardBannerTest.java
```

---

## Test Cases

### SubscriptionEnforcementIT

All tests insert a real `User` and `Subscription` (FREE plan) into PostgreSQL before running.

| Test | Action | Expected state in DB |
|---|---|---|
| `counterIncrements` | Call `execute()` once | `error_count_current_period = 1` |
| `limitBlocksIngestion` | Set counter to 4999, call `execute()` | Throws `ErrorLimitExceededException`, `limit_email_sent = true` |
| `limitEmailNotResentIfAlreadySent` | Set `limit_email_sent = true`, counter at 5000, call `execute()` | Throws exception, `emailService.sendLimitReachedEmail` not called |
| `warningFlagPersistedAt80Percent` | Set counter to 3999, call `execute()` | `warning_email_sent = true` in DB |

### SubscriptionResetIT

| Test | Action | Expected state in DB |
|---|---|---|
| `resetsExpiredPeriod` | Insert subscription with `current_period_end` = yesterday, call `execute()` | `error_count = 0`, flags false, new period dates correct |
| `doesNotResetActivePeriod` | Insert subscription with `current_period_end` = tomorrow, call `execute()` | No changes to subscription row |

### DashboardBannerTest

| Test | Mock state | Expected HTML |
|---|---|---|
| `showsRedBannerAt100Percent` | `errorCountCurrentPeriod = 5000`, FREE plan | Contains "Monthly error limit reached" |
| `showsYellowBannerAt80Percent` | `errorCountCurrentPeriod = 4000`, FREE plan | Contains "You've used" warning text |
| `noLimitBannerForBusiness` | BUSINESS plan | Neither banner present |

---

## Dependencies to Add

```xml
<!-- pom.xml -->
<dependency>
    <groupId>org.testcontainers</groupId>
    <artifactId>junit-jupiter</artifactId>
    <scope>test</scope>
</dependency>
<dependency>
    <groupId>org.testcontainers</groupId>
    <artifactId>postgresql</artifactId>
    <scope>test</scope>
</dependency>
<dependency>
    <groupId>org.testcontainers</groupId>
    <artifactId>mongodb</artifactId>
    <scope>test</scope>
</dependency>
```

---

## Key Constraints

- `EmailNotificationPort` must be mocked — no real SMTP calls in tests
- `LlmServicePort` must be mocked — no real LLM calls in tests
- Each `SubscriptionEnforcementIT` test must start with a fresh subscription row to avoid counter bleed between tests
- `DashboardBannerTest` does not use Testcontainers — keep it fast

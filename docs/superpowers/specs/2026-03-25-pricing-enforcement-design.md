# Errly — Pricing Enforcement Implementation Design

**Date:** 2026-03-25
**Status:** Approved

---

## Context

The pricing model was defined in `2026-03-23-pricing-model-design.md`. This spec covers the technical implementation of plan enforcement: subscription data model, error counting, ingestion gating, monthly reset, and dashboard feedback.

No payment processor integration is in scope. Plans are activated manually.

---

## Scope

- `subscriptions` table and JPA entity
- Subscription creation on user registration
- Atomic error counter increment + plan limit enforcement in the ingestion hot path
- HTTP 429 response when monthly limit is exceeded
- 80% warning trigger (async, non-blocking)
- Email notification on limit reached (exempt from plan restrictions)
- Email alert suppression for FREE plan
- Monthly counter reset via `@Scheduled` job
- Dashboard banners for 80% warning and 100% limit

---

## Plans Reference

| Plan     | Errors/month | Email Alerts | Retention |
|----------|-------------|--------------|-----------|
| FREE     | 5,000       | No           | 7 days    |
| PRO      | 50,000      | Yes          | 30 days   |
| BUSINESS | Unlimited   | Yes          | 90 days   |

Plan enum values stored in the database as uppercase strings: `FREE`, `PRO`, `BUSINESS`. This overrides the lowercase values mentioned in the pricing model spec — uppercase is canonical for the JPA `@Enumerated(EnumType.STRING)` mapping.

---

## 1. Data Model

### `subscriptions` table

New JPA entity `Subscription` with a one-to-one relationship to `User`.

| Column                       | Type              | Notes                                        |
|------------------------------|-------------------|----------------------------------------------|
| `id`                         | UUID              | Primary key                                  |
| `user_id`                    | UUID              | FK to `users`, unique, not null              |
| `plan`                       | VARCHAR NOT NULL  | Enum: `FREE`, `PRO`, `BUSINESS`              |
| `billing_anchor_day`         | INT NOT NULL      | Day of month the account was created (1–28)  |
| `current_period_start`       | DATE NOT NULL     | Start of current billing cycle               |
| `current_period_end`         | DATE NOT NULL     | End of current billing cycle (UTC)           |
| `error_count_current_period` | BIGINT NOT NULL   | Raw occurrence counter, default 0            |
| `warning_email_sent`         | BOOLEAN NOT NULL  | True if 80% warning email fired this cycle   |
| `limit_email_sent`           | BOOLEAN NOT NULL  | True if limit-reached email fired this cycle |
| `status`                     | VARCHAR NOT NULL  | Enum: `ACTIVE`, `CANCELED`, `PAST_DUE`      |
| `payment_provider`           | VARCHAR           | Nullable — future Stripe/LemonSqueezy        |
| `external_subscription_id`   | VARCHAR           | Nullable — Stripe subscription ID            |

`billing_anchor_day` is capped at 28 to avoid issues with February.

All dates are interpreted in UTC. The scheduler and period calculations must use UTC throughout.

### Subscription creation

When a user registers, `AuthService` creates a `Subscription` with:
- `plan = FREE`
- `status = ACTIVE`
- `billing_anchor_day = min(today.dayOfMonth, 28)` (UTC)
- `current_period_start = today` (UTC)
- `current_period_end` = first day of next month that matches `billing_anchor_day`, computed as:
  ```java
  LocalDate.now(ZoneOffset.UTC)
      .plusMonths(1)
      .withDayOfMonth(billingAnchorDay)
  ```
- `error_count_current_period = 0`
- `warning_email_sent = false`
- `limit_email_sent = false`

---

## 2. Plan Limits

Limits are defined as constants in a `PlanLimits` utility class:

```java
FREE     → 5_000L
PRO      → 50_000L
BUSINESS → Long.MAX_VALUE  // unlimited
```

The 80% warning threshold is computed as `(long) Math.ceil(limit * 0.8)`.

**BUSINESS plan exception:** when `plan == BUSINESS`, skip all limit and threshold checks entirely — no 429 is returned, no warning email is sent, no limit-reached email is sent. `Long.MAX_VALUE * 0.8` overflows when evaluated as a `double`, so the threshold formula must never be applied to BUSINESS plan.

---

## 3. Ingestion Enforcement (Hot Path)

The existing `ErrorIngestionController` authenticates via API key and resolves the `Project`. `userId` must be extracted at the **controller layer** before calling `ErrorIngestionService`, by navigating `matchedKey.getProject().getUser().getId()` (requires the `User` association to be eager or initialized within the controller's transaction). The `ingest(...)` method signature must be updated to accept `userId` as an additional `UUID` parameter.

In `ErrorIngestionService.ingest(UUID projectId, UUID userId, ...)`, before processing the error:

Inject `JdbcTemplate` into `ErrorIngestionService` via constructor injection alongside the existing dependencies.

### Step 1 — Atomic increment

Because `RETURNING` is not supported by Spring Data JPA `@Modifying` queries, the atomic increment is implemented using `JdbcTemplate`:

```java
Long newCount = jdbcTemplate.queryForObject(
    "UPDATE subscriptions " +
    "SET error_count_current_period = error_count_current_period + 1 " +
    "WHERE user_id = ? " +
    "RETURNING error_count_current_period",
    Long.class,
    userId
);
```

Then load the subscription to read `plan`, `warning_email_sent`, and `limit_email_sent` (this is a separate SELECT on an already-cached entity — acceptable overhead).

### Step 2 — Evaluate result

```
limit = PlanLimits.forPlan(subscription.getPlan())
warningThreshold = ceil(limit * 0.8)

if newCount >= limit:
    if not limit_email_sent:
        async: send limit-reached email, set limit_email_sent = true
    throw ErrorLimitExceededException

if newCount >= warningThreshold and not warning_email_sent:
    async: send 80% warning email, set warning_email_sent = true
```

Using `>=` (not `==`) for both thresholds prevents silent misses under concurrent load — the first thread to observe the count at or above the threshold fires the email.

### Step 3 — Alert suppression for FREE plan

After the limit check passes (error is accepted), check plan before dispatching alerts:

```
if subscription.getPlan() == FREE:
    skip AlertService.onNewError() and AlertService.onSpike()
    return after storing the error document
```

This suppression is applied in `ErrorIngestionService`, not in `AlertService`, to keep alert logic plan-agnostic. The existing `project.isAlertEmailsEnabled()` flag is still honored for PRO and BUSINESS plans — both checks must pass for an alert to fire.

---

## 4. HTTP 429 Response

`ErrorIngestionController` catches `ErrorLimitExceededException` and returns:

```
HTTP 429 Too Many Requests
Body: { "error": "monthly_limit_exceeded", "plan": "FREE", "limit": 5000 }
```

This allows the SDK to log locally that errors are being discarded.

---

## 5. Email Notifications

Two system emails related to limits (both exempt from plan restrictions — all users receive them regardless of plan):

### 80% Warning
- Triggered when `newCount >= warningThreshold && !warning_email_sent`
- After sending: set `warning_email_sent = true` on the subscription
- Subject: *"You've used 80% of your monthly error quota"*
- Body: current count, limit, link to upgrade

### Limit Reached
- Triggered when `newCount >= limit && !limit_email_sent`
- After sending: set `limit_email_sent = true` on the subscription
- Subject: *"Monthly error limit reached — Errly is working"*
- Body: *"Your app generated X errors this month. Upgrade for $9/mo to keep monitoring."*

Both emails are dispatched asynchronously via the existing `EmailService` to avoid blocking the ingestion path. The flag updates (`warning_email_sent`, `limit_email_sent`) are written in a separate transaction after the async dispatch is scheduled.

On monthly reset, both flags are set back to `false`.

---

## 6. Monthly Reset (`@Scheduled`)

Add `@EnableScheduling` to `ErrlyBackendApplication` or `ErrlyBackendConfig` to activate the scheduler.

A `SubscriptionResetService` runs daily at midnight UTC:

```java
@Scheduled(cron = "0 0 0 * * *", zone = "UTC")
public void resetExpiredPeriods()
```

Logic:
1. `SELECT` all subscriptions where `current_period_end <= LocalDate.now(ZoneOffset.UTC)`
2. For each subscription:
   - `error_count_current_period = 0`
   - `warning_email_sent = false`
   - `limit_email_sent = false`
   - `current_period_start = current_period_end`
   - `current_period_end = current_period_end.plusMonths(1).withDayOfMonth(billing_anchor_day)`

The `plusMonths(1).withDayOfMonth(day)` approach handles December → January correctly (Java's `LocalDate.plusMonths` handles month overflow) and keeps the cycle anchored to `billing_anchor_day` indefinitely without drift.

**Known limitation:** Errors arriving in the same millisecond window as the reset job may be counted in the old period or the new period depending on execution order. This is acceptable — the volume is negligible and corrects itself within the next request.

**Constraint:** `billing_anchor_day` must always be between 1 and 28. The creation formula (`min(dayOfMonth, 28)`) enforces this. The reset service assumes this invariant — `withDayOfMonth(billing_anchor_day)` will throw `DateTimeException` for values 29–31. Manual DB edits must respect this constraint.

---

## 7. Dashboard Banners

`DashboardController` loads the authenticated user's subscription and adds two model attributes to the Thymeleaf model:

| Attribute        | Type    | Description                                             |
|------------------|---------|---------------------------------------------------------|
| `subscription`   | `Subscription` | Full subscription entity                         |
| `usagePercent`   | `int`   | Computed in Java (see below), capped at 100. Always 0 for BUSINESS. |
| `planLimit`      | `long`  | `PlanLimits.forPlan(subscription.getPlan())`            |

Compute `usagePercent` in Java using `long` arithmetic to prevent truncation:
```java
int usagePercent = subscription.getPlan() == Plan.BUSINESS
    ? 0
    : (int) Math.min(100L, (subscription.getErrorCountCurrentPeriod() * 100L) / planLimit);
```

Template file: `dashboard.html` (existing).

Banner conditions in Thymeleaf:

```html
<!-- Red banner: limit reached -->
<div th:if="${usagePercent >= 100}" class="banner banner-red">
  Monthly limit reached. New errors are being rejected.
  <a href="/upgrade">Upgrade to keep monitoring</a>
</div>

<!-- Yellow banner: 80% warning (only shown if not at 100%) -->
<div th:if="${usagePercent >= 80 and usagePercent < 100}" class="banner banner-yellow">
  You've used <span th:text="${subscription.errorCountCurrentPeriod}"></span>
  of your <span th:text="${planLimit}"></span> monthly errors.
</div>
```

`planLimit` is also passed as a model attribute (`long`) for use in the template. For BUSINESS plan, `DashboardController` passes `planLimit = Long.MAX_VALUE` but the template must never render it directly — instead display the string `"Unlimited"` for BUSINESS subscribers (check `subscription.plan == 'BUSINESS'` in Thymeleaf before rendering the count/limit text).

For BUSINESS plan, `usagePercent` is always 0 — no banner is shown.

---

## What Is NOT in Scope

- Stripe/payment processor integration
- Slack/Discord alert enforcement (Business tier feature, built separately)
- Multi-user project membership (built separately when member system is implemented)
- Admin UI for manually changing plans (done directly in DB for now)

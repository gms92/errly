# Pricing Enforcement Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Implement plan-based error quota enforcement: subscription data model, atomic counter, 429 rejection, email notifications, monthly reset job, and dashboard banners.

**Architecture:** A new `Subscription` JPA entity (one-to-one with `User`) stores plan, billing cycle, and error counter. The ingestion hot path uses `JdbcTemplate` to atomically increment the counter and enforce limits. A `@Scheduled` job resets counters daily.

**Tech Stack:** Java 17, Spring Boot 3.2.0, Spring Data JPA, JdbcTemplate, PostgreSQL, Thymeleaf, JUnit 5, Mockito, AssertJ.

---

## File Map

| Action | File |
|--------|------|
| **Create** | `domain/Plan.java` — enum FREE / PRO / BUSINESS |
| **Create** | `domain/SubscriptionStatus.java` — enum ACTIVE / CANCELED / PAST_DUE |
| **Create** | `domain/Subscription.java` — JPA entity |
| **Create** | `repository/SubscriptionRepository.java` — Spring Data JPA repository |
| **Create** | `service/PlanLimits.java` — limit constants and helper |
| **Create** | `service/SubscriptionService.java` — counter increment, limit enforcement |
| **Create** | `service/SubscriptionResetService.java` — @Scheduled monthly reset |
| **Create** | `exception/ErrorLimitExceededException.java` — custom exception |
| **Create** | `test/.../service/SubscriptionServiceTest.java` |
| **Create** | `test/.../service/SubscriptionResetServiceTest.java` |
| **Modify** | `service/AuthService.java` — create FREE subscription on register |
| **Modify** | `service/ErrorIngestionService.java` — add userId param, call SubscriptionService, suppress FREE alerts |
| **Modify** | `api/ErrorIngestionController.java` — pass userId to ingest(), catch 429 |
| **Modify** | `web/DashboardController.java` — pass subscription + usagePercent to model |
| **Modify** | `ErrlyBackendApplication.java` — add @EnableScheduling |
| **Modify** | `test/.../service/AuthServiceTest.java` — assert subscription created on register |
| **Modify** | `test/.../service/ErrorIngestionServiceTest.java` — add userId param, test FREE suppression |
| **Modify** | `resources/templates/dashboard.html` — add banner HTML |

---

## Task 1: Plan and SubscriptionStatus enums

**Files:**
- Create: `errly-backend/src/main/java/io/errly/backend/domain/Plan.java`
- Create: `errly-backend/src/main/java/io/errly/backend/domain/SubscriptionStatus.java`

- [ ] **Step 1: Create Plan enum**

```java
package io.errly.backend.domain;

public enum Plan {
    FREE, PRO, BUSINESS
}
```

- [ ] **Step 2: Create SubscriptionStatus enum**

```java
package io.errly.backend.domain;

public enum SubscriptionStatus {
    ACTIVE, CANCELED, PAST_DUE
}
```

- [ ] **Step 3: Commit**

```bash
git add errly-backend/src/main/java/io/errly/backend/domain/Plan.java \
        errly-backend/src/main/java/io/errly/backend/domain/SubscriptionStatus.java
git commit -m "Add Plan and SubscriptionStatus enums"
```

---

## Task 2: Subscription JPA entity and repository

**Files:**
- Create: `errly-backend/src/main/java/io/errly/backend/domain/Subscription.java`
- Create: `errly-backend/src/main/java/io/errly/backend/repository/SubscriptionRepository.java`

- [ ] **Step 1: Create Subscription entity**

```java
package io.errly.backend.domain;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "subscriptions")
public class Subscription {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    @Column(name = "user_id", nullable = false, unique = true)
    private String userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Plan plan;

    @Column(name = "billing_anchor_day", nullable = false)
    private int billingAnchorDay;

    @Column(name = "current_period_start", nullable = false)
    private LocalDate currentPeriodStart;

    @Column(name = "current_period_end", nullable = false)
    private LocalDate currentPeriodEnd;

    @Column(name = "error_count_current_period", nullable = false)
    private long errorCountCurrentPeriod;

    @Column(name = "warning_email_sent", nullable = false)
    private boolean warningEmailSent;

    @Column(name = "limit_email_sent", nullable = false)
    private boolean limitEmailSent;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private SubscriptionStatus status;

    @Column(name = "payment_provider")
    private String paymentProvider;

    @Column(name = "external_subscription_id")
    private String externalSubscriptionId;

    // getters and setters

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = userId; }

    public Plan getPlan() { return plan; }
    public void setPlan(Plan plan) { this.plan = plan; }

    public int getBillingAnchorDay() { return billingAnchorDay; }
    public void setBillingAnchorDay(int billingAnchorDay) { this.billingAnchorDay = billingAnchorDay; }

    public LocalDate getCurrentPeriodStart() { return currentPeriodStart; }
    public void setCurrentPeriodStart(LocalDate currentPeriodStart) { this.currentPeriodStart = currentPeriodStart; }

    public LocalDate getCurrentPeriodEnd() { return currentPeriodEnd; }
    public void setCurrentPeriodEnd(LocalDate currentPeriodEnd) { this.currentPeriodEnd = currentPeriodEnd; }

    public long getErrorCountCurrentPeriod() { return errorCountCurrentPeriod; }
    public void setErrorCountCurrentPeriod(long errorCountCurrentPeriod) { this.errorCountCurrentPeriod = errorCountCurrentPeriod; }

    public boolean isWarningEmailSent() { return warningEmailSent; }
    public void setWarningEmailSent(boolean warningEmailSent) { this.warningEmailSent = warningEmailSent; }

    public boolean isLimitEmailSent() { return limitEmailSent; }
    public void setLimitEmailSent(boolean limitEmailSent) { this.limitEmailSent = limitEmailSent; }

    public SubscriptionStatus getStatus() { return status; }
    public void setStatus(SubscriptionStatus status) { this.status = status; }

    public String getPaymentProvider() { return paymentProvider; }
    public void setPaymentProvider(String paymentProvider) { this.paymentProvider = paymentProvider; }

    public String getExternalSubscriptionId() { return externalSubscriptionId; }
    public void setExternalSubscriptionId(String externalSubscriptionId) { this.externalSubscriptionId = externalSubscriptionId; }
}
```

- [ ] **Step 2: Create SubscriptionRepository**

```java
package io.errly.backend.repository;

import io.errly.backend.domain.Subscription;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface SubscriptionRepository extends JpaRepository<Subscription, String> {
    Optional<Subscription> findByUserId(String userId);
    List<Subscription> findAllByCurrentPeriodEndLessThanEqual(LocalDate date);
}
```

- [ ] **Step 3: Commit**

```bash
git add errly-backend/src/main/java/io/errly/backend/domain/Subscription.java \
        errly-backend/src/main/java/io/errly/backend/repository/SubscriptionRepository.java
git commit -m "Add Subscription entity and repository"
```

---

## Task 3: PlanLimits utility and ErrorLimitExceededException

**Files:**
- Create: `errly-backend/src/main/java/io/errly/backend/service/PlanLimits.java`
- Create: `errly-backend/src/main/java/io/errly/backend/exception/ErrorLimitExceededException.java`

- [ ] **Step 1: Create PlanLimits**

```java
package io.errly.backend.service;

import io.errly.backend.domain.Plan;

public final class PlanLimits {

    public static final long FREE_LIMIT     = 5_000L;
    public static final long PRO_LIMIT      = 50_000L;
    public static final long BUSINESS_LIMIT = Long.MAX_VALUE;

    private PlanLimits() {}

    public static long forPlan(Plan plan) {
        return switch (plan) {
            case FREE     -> FREE_LIMIT;
            case PRO      -> PRO_LIMIT;
            case BUSINESS -> BUSINESS_LIMIT;
        };
    }

    public static long warningThreshold(long limit) {
        return (long) Math.ceil(limit * 0.8);
    }
}
```

- [ ] **Step 2: Create ErrorLimitExceededException**

```java
package io.errly.backend.exception;

import io.errly.backend.domain.Plan;

public class ErrorLimitExceededException extends RuntimeException {

    private final Plan plan;
    private final long limit;

    public ErrorLimitExceededException(Plan plan, long limit) {
        super("Monthly error limit exceeded");
        this.plan = plan;
        this.limit = limit;
    }

    public Plan getPlan() { return plan; }
    public long getLimit() { return limit; }
}
```

- [ ] **Step 3: Commit**

```bash
git add errly-backend/src/main/java/io/errly/backend/service/PlanLimits.java \
        errly-backend/src/main/java/io/errly/backend/exception/ErrorLimitExceededException.java
git commit -m "Add PlanLimits and ErrorLimitExceededException"
```

---

## Task 4: SubscriptionService — counter increment and enforcement

**Files:**
- Create: `errly-backend/src/main/java/io/errly/backend/service/SubscriptionService.java`
- Create: `errly-backend/src/test/java/io/errly/backend/service/SubscriptionServiceTest.java`

- [ ] **Step 1: Write failing tests**

```java
package io.errly.backend.service;

import io.errly.backend.domain.Plan;
import io.errly.backend.domain.Subscription;
import io.errly.backend.domain.SubscriptionStatus;
import io.errly.backend.exception.ErrorLimitExceededException;
import io.errly.backend.repository.SubscriptionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class SubscriptionServiceTest {

    JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
    SubscriptionRepository subscriptionRepo = mock(SubscriptionRepository.class);
    EmailService emailService = mock(EmailService.class);
    TaskExecutor taskExecutor = new SyncTaskExecutor(); // runs inline in tests
    SubscriptionService service = new SubscriptionService(jdbcTemplate, subscriptionRepo, emailService, taskExecutor);

    Subscription freeSub;

    @BeforeEach
    void setUp() {
        freeSub = new Subscription();
        freeSub.setUserId("user-1");
        freeSub.setPlan(Plan.FREE);
        freeSub.setStatus(SubscriptionStatus.ACTIVE);
        freeSub.setErrorCountCurrentPeriod(0L);
        freeSub.setWarningEmailSent(false);
        freeSub.setLimitEmailSent(false);
        freeSub.setCurrentPeriodEnd(LocalDate.now().plusMonths(1));
    }

    @Test
    void acceptsErrorWhenBelowLimit() {
        when(jdbcTemplate.queryForObject(anyString(), eq(Long.class), eq("user-1"))).thenReturn(100L);
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(freeSub));

        assertThatCode(() -> service.incrementAndEnforce("user-1")).doesNotThrowAnyException();
    }

    @Test
    void throws429WhenLimitReached() {
        when(jdbcTemplate.queryForObject(anyString(), eq(Long.class), eq("user-1"))).thenReturn(5001L);
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(freeSub));

        assertThatThrownBy(() -> service.incrementAndEnforce("user-1"))
            .isInstanceOf(ErrorLimitExceededException.class);
    }

    @Test
    void sendsLimitEmailOnceWhenLimitReached() {
        when(jdbcTemplate.queryForObject(anyString(), eq(Long.class), eq("user-1"))).thenReturn(5000L);
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(freeSub));

        assertThatThrownBy(() -> service.incrementAndEnforce("user-1"))
            .isInstanceOf(ErrorLimitExceededException.class);

        verify(emailService).sendLimitReachedEmail(freeSub);
        verify(subscriptionRepo).save(argThat(s -> s.isLimitEmailSent()));
    }

    @Test
    void doesNotSendLimitEmailIfAlreadySent() {
        freeSub.setLimitEmailSent(true);
        when(jdbcTemplate.queryForObject(anyString(), eq(Long.class), eq("user-1"))).thenReturn(5001L);
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(freeSub));

        assertThatThrownBy(() -> service.incrementAndEnforce("user-1"))
            .isInstanceOf(ErrorLimitExceededException.class);

        verify(emailService, never()).sendLimitReachedEmail(any());
    }

    @Test
    void sendsWarningEmailOnceAt80Percent() {
        when(jdbcTemplate.queryForObject(anyString(), eq(Long.class), eq("user-1"))).thenReturn(4000L);
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(freeSub));

        service.incrementAndEnforce("user-1");

        verify(emailService).sendWarningEmail(freeSub);
        verify(subscriptionRepo).save(argThat(s -> s.isWarningEmailSent()));
    }

    @Test
    void doesNotSendWarningEmailIfAlreadySent() {
        freeSub.setWarningEmailSent(true);
        when(jdbcTemplate.queryForObject(anyString(), eq(Long.class), eq("user-1"))).thenReturn(4000L);
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(freeSub));

        service.incrementAndEnforce("user-1");

        verify(emailService, never()).sendWarningEmail(any());
    }

    @Test
    void businessPlanNeverThrows() {
        Subscription bizSub = new Subscription();
        bizSub.setUserId("user-2");
        bizSub.setPlan(Plan.BUSINESS);
        bizSub.setStatus(SubscriptionStatus.ACTIVE);
        bizSub.setWarningEmailSent(false);
        bizSub.setLimitEmailSent(false);

        when(jdbcTemplate.queryForObject(anyString(), eq(Long.class), eq("user-2"))).thenReturn(Long.MAX_VALUE);
        when(subscriptionRepo.findByUserId("user-2")).thenReturn(Optional.of(bizSub));

        assertThatCode(() -> service.incrementAndEnforce("user-2")).doesNotThrowAnyException();
        verify(emailService, never()).sendWarningEmail(any());
        verify(emailService, never()).sendLimitReachedEmail(any());
    }
}
```

- [ ] **Step 2: Run tests — expect compilation failure (SubscriptionService doesn't exist yet)**

```bash
cd errly-backend && mvn test -pl . -Dtest=SubscriptionServiceTest -q 2>&1 | tail -20
```

Expected: compilation error — `SubscriptionService` not found.

- [ ] **Step 3: Implement SubscriptionService**

Add `sendWarningEmail` and `sendLimitReachedEmail` to `EmailService`. Follow the existing pattern in `EmailService` (Thymeleaf + JavaMailSender). Use the account owner's email (`userRepo.findById(subscription.getUserId())`).

Subject and body per spec:
- Warning: subject `"You've used 80% of your monthly error quota"`, body includes current count, plan limit, upgrade link
- Limit reached: subject `"Monthly error limit reached — Errly is working"`, body: `"Your app generated X errors this month. Upgrade for $9/mo to keep monitoring."`

Create Thymeleaf templates `warning-email.html` and `limit-reached-email.html` following the structure of the existing email template.

In `EmailService.java`, add (with real implementation matching existing send patterns):
```java
public void sendWarningEmail(Subscription subscription) {
    // implement using existing JavaMailSender + Thymeleaf pattern
}

public void sendLimitReachedEmail(Subscription subscription) {
    // implement using existing JavaMailSender + Thymeleaf pattern
}
```

Then create `SubscriptionService.java`:

```java
package io.errly.backend.service;

import io.errly.backend.domain.Plan;
import io.errly.backend.domain.Subscription;
import io.errly.backend.exception.ErrorLimitExceededException;
import io.errly.backend.repository.SubscriptionRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SubscriptionService {

    private final JdbcTemplate jdbcTemplate;
    private final SubscriptionRepository subscriptionRepo;
    private final EmailService emailService;
    private final TaskExecutor taskExecutor;

    public SubscriptionService(JdbcTemplate jdbcTemplate,
                               SubscriptionRepository subscriptionRepo,
                               EmailService emailService,
                               @Qualifier("errlyTaskExecutor") TaskExecutor taskExecutor) {
        this.jdbcTemplate = jdbcTemplate;
        this.subscriptionRepo = subscriptionRepo;
        this.emailService = emailService;
        this.taskExecutor = taskExecutor;
    }

    @Transactional
    public void incrementAndEnforce(String userId) {
        Long newCount = jdbcTemplate.queryForObject(
            "UPDATE subscriptions " +
            "SET error_count_current_period = error_count_current_period + 1 " +
            "WHERE user_id = ? " +
            "RETURNING error_count_current_period",
            Long.class,
            userId
        );

        Subscription sub = subscriptionRepo.findByUserId(userId)
            .orElseThrow(() -> new IllegalStateException("No subscription for user: " + userId));

        if (sub.getPlan() == Plan.BUSINESS) {
            return; // unlimited — skip all checks
        }

        long limit = PlanLimits.forPlan(sub.getPlan());
        long warningThreshold = PlanLimits.warningThreshold(limit);

        if (newCount >= limit) {
            if (!sub.isLimitEmailSent()) {
                sub.setLimitEmailSent(true);
                subscriptionRepo.save(sub);
                // dispatch async so it doesn't block the hot path
                taskExecutor.execute(() -> emailService.sendLimitReachedEmail(sub));
            }
            throw new ErrorLimitExceededException(sub.getPlan(), limit);
        }

        if (newCount >= warningThreshold && !sub.isWarningEmailSent()) {
            sub.setWarningEmailSent(true);
            subscriptionRepo.save(sub);
            // dispatch async so it doesn't block the hot path
            taskExecutor.execute(() -> emailService.sendWarningEmail(sub));
        }
    }
}
```

- [ ] **Step 4: Run tests — expect all pass**

```bash
cd errly-backend && mvn test -pl . -Dtest=SubscriptionServiceTest -q 2>&1 | tail -20
```

Expected: `BUILD SUCCESS`, 7 tests pass.

- [ ] **Step 5: Commit**

```bash
git add errly-backend/src/main/java/io/errly/backend/service/SubscriptionService.java \
        errly-backend/src/main/java/io/errly/backend/service/EmailService.java \
        errly-backend/src/test/java/io/errly/backend/service/SubscriptionServiceTest.java
git commit -m "Add SubscriptionService with limit enforcement"
```

---

## Task 5: SubscriptionResetService — monthly counter reset

**Files:**
- Create: `errly-backend/src/main/java/io/errly/backend/service/SubscriptionResetService.java`
- Create: `errly-backend/src/test/java/io/errly/backend/service/SubscriptionResetServiceTest.java`

- [ ] **Step 1: Write failing tests**

```java
package io.errly.backend.service;

import io.errly.backend.domain.Subscription;
import io.errly.backend.domain.Plan;
import io.errly.backend.domain.SubscriptionStatus;
import io.errly.backend.repository.SubscriptionRepository;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class SubscriptionResetServiceTest {

    SubscriptionRepository subscriptionRepo = mock(SubscriptionRepository.class);
    SubscriptionResetService service = new SubscriptionResetService(subscriptionRepo);

    @Test
    void resetsExpiredSubscription() {
        Subscription sub = new Subscription();
        sub.setUserId("user-1");
        sub.setPlan(Plan.FREE);
        sub.setBillingAnchorDay(15);
        sub.setCurrentPeriodEnd(LocalDate.of(2026, 3, 15));
        sub.setErrorCountCurrentPeriod(4500L);
        sub.setWarningEmailSent(true);
        sub.setLimitEmailSent(false);

        when(subscriptionRepo.findAllByCurrentPeriodEndLessThanEqual(any())).thenReturn(List.of(sub));

        service.resetExpiredPeriods();

        verify(subscriptionRepo).save(argThat(s ->
            s.getErrorCountCurrentPeriod() == 0 &&
            !s.isWarningEmailSent() &&
            !s.isLimitEmailSent() &&
            s.getCurrentPeriodStart().equals(LocalDate.of(2026, 3, 15)) &&
            s.getCurrentPeriodEnd().equals(LocalDate.of(2026, 4, 15))
        ));
    }

    @Test
    void handlesDecemberToJanuaryRollover() {
        Subscription sub = new Subscription();
        sub.setBillingAnchorDay(10);
        sub.setCurrentPeriodEnd(LocalDate.of(2026, 12, 10));
        sub.setErrorCountCurrentPeriod(0L);
        sub.setWarningEmailSent(false);
        sub.setLimitEmailSent(false);

        when(subscriptionRepo.findAllByCurrentPeriodEndLessThanEqual(any())).thenReturn(List.of(sub));

        service.resetExpiredPeriods();

        verify(subscriptionRepo).save(argThat(s ->
            s.getCurrentPeriodEnd().equals(LocalDate.of(2027, 1, 10))
        ));
    }

    @Test
    void doesNotResetSubscriptionNotYetExpired() {
        when(subscriptionRepo.findAllByCurrentPeriodEndLessThanEqual(any())).thenReturn(List.of());

        service.resetExpiredPeriods();

        verify(subscriptionRepo, never()).save(any());
    }
}
```

- [ ] **Step 2: Run tests — expect compilation failure**

```bash
cd errly-backend && mvn test -pl . -Dtest=SubscriptionResetServiceTest -q 2>&1 | tail -10
```

Expected: compilation error — `SubscriptionResetService` not found.

- [ ] **Step 3: Implement SubscriptionResetService**

```java
package io.errly.backend.service;

import io.errly.backend.domain.Subscription;
import io.errly.backend.repository.SubscriptionRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

@Service
public class SubscriptionResetService {

    private final SubscriptionRepository subscriptionRepo;

    public SubscriptionResetService(SubscriptionRepository subscriptionRepo) {
        this.subscriptionRepo = subscriptionRepo;
    }

    @Scheduled(cron = "0 0 0 * * *", zone = "UTC")
    public void resetExpiredPeriods() {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        List<Subscription> expired = subscriptionRepo.findAllByCurrentPeriodEndLessThanEqual(today);

        for (Subscription sub : expired) {
            LocalDate oldEnd = sub.getCurrentPeriodEnd();
            sub.setCurrentPeriodStart(oldEnd);
            sub.setCurrentPeriodEnd(oldEnd.plusMonths(1).withDayOfMonth(sub.getBillingAnchorDay()));
            sub.setErrorCountCurrentPeriod(0L);
            sub.setWarningEmailSent(false);
            sub.setLimitEmailSent(false);
            subscriptionRepo.save(sub);
        }
    }
}
```

- [ ] **Step 4: Enable scheduling in ErrlyBackendApplication**

Add `@EnableScheduling` to `ErrlyBackendApplication.java`:

```java
@SpringBootApplication
@EnableScheduling  // add this
public class ErrlyBackendApplication {
```

Also add the import: `import org.springframework.scheduling.annotation.EnableScheduling;`

- [ ] **Step 5: Run tests — expect all pass**

```bash
cd errly-backend && mvn test -pl . -Dtest=SubscriptionResetServiceTest -q 2>&1 | tail -10
```

Expected: `BUILD SUCCESS`, 3 tests pass.

- [ ] **Step 6: Commit**

```bash
git add errly-backend/src/main/java/io/errly/backend/service/SubscriptionResetService.java \
        errly-backend/src/main/java/io/errly/backend/ErrlyBackendApplication.java \
        errly-backend/src/test/java/io/errly/backend/service/SubscriptionResetServiceTest.java
git commit -m "Add SubscriptionResetService and enable scheduling"
```

---

## Task 6: Create FREE subscription on user registration

**Files:**
- Modify: `errly-backend/src/main/java/io/errly/backend/service/AuthService.java`
- Modify: `errly-backend/src/test/java/io/errly/backend/service/AuthServiceTest.java`

- [ ] **Step 1: Add failing test to AuthServiceTest**

Add this test to the existing `AuthServiceTest` class (add `SubscriptionRepository` mock to the top of the class):

```java
// add at top of class:
SubscriptionRepository subscriptionRepo = mock(SubscriptionRepository.class);
// update AuthService constructor call to include subscriptionRepo:
AuthService authService = new AuthService(userRepo, encoder, subscriptionRepo);
```

```java
@Test
void createsFreePlanSubscriptionOnRegister() {
    when(userRepo.findByEmail("test@example.com")).thenReturn(Optional.empty());
    when(userRepo.save(any())).thenAnswer(i -> {
        User u = i.getArgument(0);
        u.setId(UUID.randomUUID().toString());
        return u;
    });
    when(subscriptionRepo.save(any())).thenAnswer(i -> i.getArgument(0));

    authService.register("test@example.com", "password123");

    verify(subscriptionRepo).save(argThat(s ->
        s.getPlan() == Plan.FREE &&
        s.getStatus() == SubscriptionStatus.ACTIVE &&
        s.getErrorCountCurrentPeriod() == 0 &&
        !s.isWarningEmailSent() &&
        !s.isLimitEmailSent() &&
        s.getBillingAnchorDay() >= 1 && s.getBillingAnchorDay() <= 28
    ));
}
```

- [ ] **Step 2: Run tests — existing tests should still pass, new one fails**

```bash
cd errly-backend && mvn test -pl . -Dtest=AuthServiceTest -q 2>&1 | tail -10
```

Expected: compilation error (AuthService constructor doesn't accept SubscriptionRepository yet).

- [ ] **Step 3: Update AuthService**

```java
package io.errly.backend.service;

import io.errly.backend.domain.*;
import io.errly.backend.repository.SubscriptionRepository;
import io.errly.backend.repository.UserRepository;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.ZoneOffset;

@Service
public class AuthService {

    private final UserRepository userRepo;
    private final BCryptPasswordEncoder encoder;
    private final SubscriptionRepository subscriptionRepo;

    public AuthService(UserRepository userRepo,
                       BCryptPasswordEncoder encoder,
                       SubscriptionRepository subscriptionRepo) {
        this.userRepo = userRepo;
        this.encoder = encoder;
        this.subscriptionRepo = subscriptionRepo;
    }

    public User register(String email, String password) {
        if (userRepo.findByEmail(email).isPresent()) {
            throw new IllegalArgumentException("Email already registered");
        }
        User user = new User();
        user.setEmail(email);
        user.setPasswordHash(encoder.encode(password));
        User saved = userRepo.save(user);

        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        int anchorDay = Math.min(today.getDayOfMonth(), 28);

        Subscription sub = new Subscription();
        sub.setUserId(saved.getId());
        sub.setPlan(Plan.FREE);
        sub.setStatus(SubscriptionStatus.ACTIVE);
        sub.setBillingAnchorDay(anchorDay);
        sub.setCurrentPeriodStart(today);
        sub.setCurrentPeriodEnd(today.plusMonths(1).withDayOfMonth(anchorDay));
        sub.setErrorCountCurrentPeriod(0L);
        sub.setWarningEmailSent(false);
        sub.setLimitEmailSent(false);
        subscriptionRepo.save(sub);

        return saved;
    }

    public User authenticate(String email, String password) {
        User user = userRepo.findByEmail(email)
            .orElseThrow(() -> new IllegalArgumentException("Invalid credentials"));
        if (!encoder.matches(password, user.getPasswordHash())) {
            throw new IllegalArgumentException("Invalid credentials");
        }
        return user;
    }
}
```

- [ ] **Step 4: Run tests — expect all pass**

```bash
cd errly-backend && mvn test -pl . -Dtest=AuthServiceTest -q 2>&1 | tail -10
```

Expected: `BUILD SUCCESS`, all 5 tests pass.

- [ ] **Step 5: Commit**

```bash
git add errly-backend/src/main/java/io/errly/backend/service/AuthService.java \
        errly-backend/src/test/java/io/errly/backend/service/AuthServiceTest.java
git commit -m "Create FREE subscription on user registration"
```

---

## Task 7: Wire SubscriptionService into ingestion hot path

**Files:**
- Modify: `errly-backend/src/main/java/io/errly/backend/service/ErrorIngestionService.java`
- Modify: `errly-backend/src/main/java/io/errly/backend/api/ErrorIngestionController.java`
- Modify: `errly-backend/src/test/java/io/errly/backend/service/ErrorIngestionServiceTest.java`

- [ ] **Step 1: Add failing tests to ErrorIngestionServiceTest**

At the top of the existing `ErrorIngestionServiceTest` class, add `SubscriptionService` mock and update the service constructor:

```java
// add at top of class:
SubscriptionService subscriptionService = mock(SubscriptionService.class);
// update service constructor:
ErrorIngestionService service = new ErrorIngestionService(repo, llm, mongoTemplate, taskExecutor, alertService, subscriptionService);
```

Add these new tests:

```java
@Test
void suppressesAlertsForFreePlan() {
    when(repo.findByProjectIdAndTopClassAndTopMethodAndTopLine(any(), any(), any(), anyInt()))
        .thenReturn(Optional.empty());
    when(repo.save(any())).thenAnswer(i -> i.getArgument(0));
    when(llm.analyze(any())).thenReturn("analysis");

    service.ingest("project-1", "user-1", Plan.FREE, buildPayload());

    verify(alertService, never()).onNewError(any(), any());
}

@Test
void sendsAlertsForProPlan() {
    when(repo.findByProjectIdAndTopClassAndTopMethodAndTopLine(any(), any(), any(), anyInt()))
        .thenReturn(Optional.empty());
    when(repo.save(any())).thenAnswer(i -> i.getArgument(0));
    when(llm.analyze(any())).thenReturn("analysis");

    service.ingest("project-1", "user-1", Plan.PRO, buildPayload());

    verify(alertService).onNewError(any(), any());
}
```

Also update all existing test calls from `service.ingest("project-1", payload)` to `service.ingest("project-1", "user-1", Plan.FREE, payload)`. Note: `SubscriptionService.incrementAndEnforce` is already mocked (does nothing by default) so existing tests still pass.

- [ ] **Step 2: Run tests — expect compilation failure**

```bash
cd errly-backend && mvn test -pl . -Dtest=ErrorIngestionServiceTest -q 2>&1 | tail -10
```

Expected: compilation error (wrong ingest signature).

- [ ] **Step 3: Update ErrorIngestionService**

Update the constructor to accept `SubscriptionService` and update the `ingest` method signature:

```java
// Add to imports:
import io.errly.backend.domain.Plan;
import io.errly.backend.service.SubscriptionService;

// Add field:
private final SubscriptionService subscriptionService;

// Update constructor (add subscriptionService as last param):
public ErrorIngestionService(
        ErrorDocumentRepository repo,
        LlmService llmService,
        MongoTemplate mongoTemplate,
        @Qualifier("errlyTaskExecutor") TaskExecutor taskExecutor,
        AlertService alertService,
        SubscriptionService subscriptionService) {
    this.repo = repo;
    this.llmService = llmService;
    this.mongoTemplate = mongoTemplate;
    this.taskExecutor = taskExecutor;
    this.alertService = alertService;
    this.subscriptionService = subscriptionService;
}

// Update ingest signature:
public ErrorDocument ingest(String projectId, String userId, Plan plan, Map<String, Object> payload) {
```

Inside `ingest`, add `subscriptionService.incrementAndEnforce(userId)` as the **first line** before any other logic.

For alert suppression, wrap `alertService.onNewError(...)` and `alertService.onSpike(...)` calls:

```java
// Replace direct alertService.onNewError(...) call with:
if (plan != Plan.FREE) {
    alertService.onNewError(projectId, finalSaved);
}

// Replace direct alertService.onSpike(...) call with:
// Check the existing onSpike call site — it likely already guards on recentHits >= 5.
// Do NOT duplicate that threshold check. Only add the plan guard:
if (plan != Plan.FREE) {
    alertService.onSpike(projectId, doc);
}
// Keep the existing recentHits >= 5 condition that wraps the onSpike call intact.
```

- [ ] **Step 4: Update ErrorIngestionController to pass userId and plan**

In `ErrorIngestionController.ingest(...)`, after resolving `matchedKey`:

```java
// Replace:
String projectId = matchedKey.get().getProject().getId();
ingestionService.ingest(projectId, payload);

// With:
ApiKey key = matchedKey.get();
String projectId = key.getProject().getId();
String userId = key.getProject().getUser().getId();

// Load plan from subscription (inject SubscriptionRepository into controller):
Plan plan = subscriptionRepo.findByUserId(userId)
    .map(Subscription::getPlan)
    .orElse(Plan.FREE);

ingestionService.ingest(projectId, userId, plan, payload);
```

Add `SubscriptionRepository subscriptionRepo` to the controller constructor. Add necessary imports for `Subscription`, `Plan`, `SubscriptionRepository`.

Also add exception handler for `ErrorLimitExceededException`:

```java
// Add to ErrorIngestionController:
import io.errly.backend.exception.ErrorLimitExceededException;
import org.springframework.http.HttpStatus;

// Add method:
@ExceptionHandler(ErrorLimitExceededException.class)
public ResponseEntity<Map<String, Object>> handleLimitExceeded(ErrorLimitExceededException ex) {
    return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).body(Map.of(
        "error", "monthly_limit_exceeded",
        "plan", ex.getPlan().name(),
        "limit", ex.getLimit()
    ));
}
```

**Important:** `Project.user` is a `@ManyToOne` — verify it is `FetchType.EAGER` or that the controller calls `getUser()` within a transaction. If `FetchType.LAZY`, annotate the controller method with `@Transactional(readOnly = true)` or change the fetch type to `EAGER` on `Project.user`.

- [ ] **Step 5: Run tests — expect all pass**

```bash
cd errly-backend && mvn test -pl . -Dtest=ErrorIngestionServiceTest -q 2>&1 | tail -10
```

Expected: `BUILD SUCCESS`, all tests pass (including pre-existing ones).

- [ ] **Step 6: Commit**

```bash
git add errly-backend/src/main/java/io/errly/backend/service/ErrorIngestionService.java \
        errly-backend/src/main/java/io/errly/backend/api/ErrorIngestionController.java \
        errly-backend/src/test/java/io/errly/backend/service/ErrorIngestionServiceTest.java
git commit -m "Wire subscription enforcement into ingestion hot path"
```

---

## Task 8: Dashboard banners

**Files:**
- Modify: `errly-backend/src/main/java/io/errly/backend/web/DashboardController.java`
- Modify: `errly-backend/src/main/resources/templates/dashboard.html`

- [ ] **Step 1: Update DashboardController**

Add `SubscriptionRepository` to the constructor and pass subscription data to model:

```java
// Add import:
import io.errly.backend.domain.Plan;
import io.errly.backend.domain.Subscription;
import io.errly.backend.repository.SubscriptionRepository;
import io.errly.backend.service.PlanLimits;

// Add field and constructor param:
private final SubscriptionRepository subscriptionRepo;

// In dashboard() method, after resolving userId, add:
Subscription subscription = subscriptionRepo.findByUserId(userId).orElse(null);
if (subscription != null) {
    long planLimit = PlanLimits.forPlan(subscription.getPlan());
    int usagePercent = subscription.getPlan() == Plan.BUSINESS
        ? 0
        : (int) Math.min(100L, (subscription.getErrorCountCurrentPeriod() * 100L) / planLimit);
    model.addAttribute("subscription", subscription);
    model.addAttribute("usagePercent", usagePercent);
    model.addAttribute("planLimit", planLimit);
}
```

- [ ] **Step 2: Add banners to dashboard.html**

Find the opening `<body>` tag or main content area in `dashboard.html` and add the banners immediately after the `<nav>` element (or at the top of the main content section):

```html
<!-- Limit reached banner -->
<div th:if="${usagePercent != null and usagePercent >= 100}"
     style="background:#dc2626;color:white;padding:12px 24px;text-align:center;font-weight:600;">
  Monthly error limit reached. New errors are being rejected.
  <a href="/upgrade" style="color:white;margin-left:12px;text-decoration:underline;">Upgrade to keep monitoring</a>
</div>

<!-- 80% warning banner -->
<div th:if="${usagePercent != null and usagePercent >= 80 and usagePercent < 100}"
     style="background:#d97706;color:white;padding:12px 24px;text-align:center;font-weight:600;">
  You've used
  <span th:text="${subscription.errorCountCurrentPeriod}"></span>
  of your
  <span th:if="${subscription.plan.name() != 'BUSINESS'}" th:text="${planLimit}"></span>
  <span th:if="${subscription.plan.name() == 'BUSINESS'}">Unlimited</span>
  monthly errors.
</div>
```

- [ ] **Step 3: Run full test suite**

```bash
cd errly-backend && mvn test -q 2>&1 | tail -15
```

Expected: `BUILD SUCCESS`, all tests pass.

- [ ] **Step 4: Commit**

```bash
git add errly-backend/src/main/java/io/errly/backend/web/DashboardController.java \
        errly-backend/src/main/resources/templates/dashboard.html
git commit -m "Add usage banners to dashboard"
```

---

## Task 9: Run full test suite and verify

- [ ] **Step 1: Run all tests**

```bash
cd errly-backend && mvn test 2>&1 | tail -20
```

Expected: `BUILD SUCCESS`. All test classes pass:
- `AuthServiceTest` — 5 tests
- `ErrorIngestionServiceTest` — 13+ tests
- `SubscriptionServiceTest` — 7 tests
- `SubscriptionResetServiceTest` — 3 tests
- `AlertServiceTest`, `AlertRateLimiterTest`, `ProjectServiceTest`, `StubLlmServiceTest`, `DashboardControllerTest`, `ProjectAlertControllerTest` — all still passing

- [ ] **Step 2: Final commit if anything unstaged**

```bash
cd errly-backend && git status
```

If clean, done. If not:

```bash
git add -p && git commit -m "Fix remaining issues after full test run"
```

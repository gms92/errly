# Subscription Integration Tests Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add integration tests that validate subscription enforcement, period reset, and dashboard banners against real databases.

**Architecture:** Misto — `@SpringBootTest(webEnvironment = NONE)` + Testcontainers (PostgreSQL + MongoDB) para os use cases de subscription, `@WebMvcTest` para os banners do dashboard. Os use cases são chamados diretamente (sem HTTP), verificando estado real no banco via repositório JPA. `EmailNotificationPort` e `LlmServicePort` são mockados em ambas as suites.

**Tech Stack:** Spring Boot 3.2, JUnit 5, Testcontainers 1.19 (postgresql + mongodb), AssertJ, Mockito, `@MockBean`

---

## File Structure

| Ação | Arquivo |
|---|---|
| Modify | `errly-backend/pom.xml` — adicionar dependências Testcontainers |
| Create | `errly-backend/src/test/resources/application-integration.properties` — config de datasource sobrescrita para Testcontainers |
| Create | `errly-backend/src/test/java/io/errly/backend/integration/IntegrationTestBase.java` — base com containers e mocks |
| Create | `errly-backend/src/test/java/io/errly/backend/integration/SubscriptionEnforcementIT.java` — 4 testes de enforcement |
| Create | `errly-backend/src/test/java/io/errly/backend/integration/SubscriptionResetIT.java` — 2 testes de reset |
| Create | `errly-backend/src/test/java/io/errly/backend/controllers/DashboardBannerTest.java` — 3 testes de banner |

---

## Task 1: Add Testcontainers dependencies to pom.xml

**Files:**
- Modify: `errly-backend/pom.xml`

- [ ] **Step 1: Add Testcontainers BOM and dependencies**

Abrir `errly-backend/pom.xml` e adicionar dentro de `<dependencies>`:

```xml
<dependency>
    <groupId>org.testcontainers</groupId>
    <artifactId>junit-jupiter</artifactId>
    <version>1.19.3</version>
    <scope>test</scope>
</dependency>
<dependency>
    <groupId>org.testcontainers</groupId>
    <artifactId>postgresql</artifactId>
    <version>1.19.3</version>
    <scope>test</scope>
</dependency>
<dependency>
    <groupId>org.testcontainers</groupId>
    <artifactId>mongodb</artifactId>
    <version>1.19.3</version>
    <scope>test</scope>
</dependency>
```

- [ ] **Step 2: Verify dependencies resolve**

```bash
cd errly-backend && mvn dependency:resolve -q
```

Expected: BUILD SUCCESS sem erros de resolução.

- [ ] **Step 3: Commit**

```bash
git add errly-backend/pom.xml
git commit -m "Add Testcontainers dependencies for integration tests"
```

---

## Task 2: Create IntegrationTestBase

**Files:**
- Create: `errly-backend/src/test/java/io/errly/backend/integration/IntegrationTestBase.java`

- [ ] **Step 1: Criar o arquivo base**

```java
package io.errly.backend.integration;

import io.errly.backend.domain.port.EmailNotificationPort;
import io.errly.backend.domain.port.LlmServicePort;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MongoDBContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import io.errly.backend.repository.SubscriptionRepository;
import io.errly.backend.repository.UserRepository;

@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
public abstract class IntegrationTestBase {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Container
    static MongoDBContainer mongo = new MongoDBContainer("mongo:7");

    @DynamicPropertySource
    static void overrideProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.data.mongodb.uri", mongo::getReplicaSetUrl);
        registry.add("spring.mail.host", () -> "localhost");
        registry.add("spring.mail.port", () -> "1025");
    }

    @MockBean
    protected EmailNotificationPort emailNotificationPort;

    @MockBean
    protected LlmServicePort llmServicePort;

    @Autowired
    protected SubscriptionRepository subscriptionRepository;

    @Autowired
    protected UserRepository userRepository;

    @BeforeEach
    void cleanDatabase() {
        subscriptionRepository.deleteAll();
        userRepository.deleteAll();
    }
}
```

- [ ] **Step 2: Verificar que compila**

```bash
cd errly-backend && mvn test-compile -q
```

Expected: BUILD SUCCESS.

- [ ] **Step 3: Commit**

```bash
git add errly-backend/src/test/java/io/errly/backend/integration/IntegrationTestBase.java
git commit -m "Add IntegrationTestBase with Testcontainers for PostgreSQL and MongoDB"
```

---

## Task 3: SubscriptionEnforcementIT — contador e warning

**Files:**
- Create: `errly-backend/src/test/java/io/errly/backend/integration/SubscriptionEnforcementIT.java`

Estes dois primeiros testes cobrem: incremento normal e flag de warning aos 80%.

- [ ] **Step 1: Criar helpers de setup no arquivo de teste**

```java
package io.errly.backend.integration;

import io.errly.backend.application.usecase.subscription.EnforceSubscriptionLimitUseCase;
import io.errly.backend.domain.Plan;
import io.errly.backend.domain.Subscription;
import io.errly.backend.domain.SubscriptionStatus;
import io.errly.backend.domain.User;
import io.errly.backend.exception.ErrorLimitExceededException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class SubscriptionEnforcementIT extends IntegrationTestBase {

    @Autowired
    EnforceSubscriptionLimitUseCase enforceSubscriptionLimit;

    private User createUser(String email) {
        User user = new User();
        user.setEmail(email);
        user.setPasswordHash("hash");
        return userRepository.save(user);
    }

    private Subscription createFreeSubscription(String userId, long errorCount) {
        Subscription sub = new Subscription();
        sub.setUserId(userId);
        sub.setPlan(Plan.FREE);
        sub.setStatus(SubscriptionStatus.ACTIVE);
        sub.setBillingAnchorDay(1);
        sub.setCurrentPeriodStart(LocalDate.now().withDayOfMonth(1));
        sub.setCurrentPeriodEnd(LocalDate.now().plusMonths(1).withDayOfMonth(1));
        sub.setErrorCountCurrentPeriod(errorCount);
        sub.setWarningEmailSent(false);
        sub.setLimitEmailSent(false);
        return subscriptionRepository.save(sub);
    }
```

- [ ] **Step 2: Escrever teste `counterIncrements`**

Adicionar dentro da classe:

```java
    @Test
    void counterIncrements() {
        User user = createUser("counter@test.com");
        createFreeSubscription(user.getId(), 0L);

        enforceSubscriptionLimit.execute(new EnforceSubscriptionLimitUseCase.Input(user.getId()));

        Subscription updated = subscriptionRepository.findByUserId(user.getId()).orElseThrow();
        assertThat(updated.getErrorCountCurrentPeriod()).isEqualTo(1L);
    }
```

- [ ] **Step 3: Rodar para verificar que passa**

```bash
cd errly-backend && mvn test -pl . -Dtest=SubscriptionEnforcementIT#counterIncrements -q
```

Expected: PASS.

- [ ] **Step 4: Escrever teste `warningFlagPersistedAt80Percent`**

Adicionar dentro da classe:

```java
    @Test
    void warningFlagPersistedAt80Percent() {
        User user = createUser("warning@test.com");
        // FREE limit = 5000, 80% = 4000. Colocar em 3999 para que após +1 fique em 4000.
        createFreeSubscription(user.getId(), 3999L);

        enforceSubscriptionLimit.execute(new EnforceSubscriptionLimitUseCase.Input(user.getId()));

        Subscription updated = subscriptionRepository.findByUserId(user.getId()).orElseThrow();
        assertThat(updated.isWarningEmailSent()).isTrue();
        assertThat(updated.getErrorCountCurrentPeriod()).isEqualTo(4000L);
    }
```

- [ ] **Step 5: Rodar para verificar que passa**

```bash
cd errly-backend && mvn test -pl . -Dtest=SubscriptionEnforcementIT#warningFlagPersistedAt80Percent -q
```

Expected: PASS.

- [ ] **Step 6: Commit**

```bash
git add errly-backend/src/test/java/io/errly/backend/integration/SubscriptionEnforcementIT.java
git commit -m "Add integration tests for subscription counter and warning flag"
```

---

## Task 4: SubscriptionEnforcementIT — bloqueio no limite

- [ ] **Step 1: Escrever teste `limitBlocksIngestingAndSetsFlag`**

Adicionar dentro da classe `SubscriptionEnforcementIT`:

```java
    @Test
    void limitBlocksIngestingAndSetsFlag() {
        User user = createUser("limit@test.com");
        // FREE limit = 5000. Colocar em 4999 para que após +1 fique em 5000 (>= limit).
        createFreeSubscription(user.getId(), 4999L);

        assertThatThrownBy(() ->
            enforceSubscriptionLimit.execute(new EnforceSubscriptionLimitUseCase.Input(user.getId()))
        ).isInstanceOf(ErrorLimitExceededException.class);

        Subscription updated = subscriptionRepository.findByUserId(user.getId()).orElseThrow();
        assertThat(updated.isLimitEmailSent()).isTrue();
        assertThat(updated.getErrorCountCurrentPeriod()).isEqualTo(5000L);
    }
```

- [ ] **Step 2: Rodar para verificar que passa**

```bash
cd errly-backend && mvn test -pl . -Dtest=SubscriptionEnforcementIT#limitBlocksIngestingAndSetsFlag -q
```

Expected: PASS.

- [ ] **Step 3: Escrever teste `limitEmailNotResentIfAlreadySent`**

Adicionar dentro da classe `SubscriptionEnforcementIT`:

```java
    @Test
    void limitEmailNotResentIfAlreadySent() {
        User user = createUser("noresend@test.com");
        Subscription sub = createFreeSubscription(user.getId(), 4999L);
        sub.setLimitEmailSent(true);
        subscriptionRepository.save(sub);

        assertThatThrownBy(() ->
            enforceSubscriptionLimit.execute(new EnforceSubscriptionLimitUseCase.Input(user.getId()))
        ).isInstanceOf(ErrorLimitExceededException.class);

        verify(emailNotificationPort, never()).sendLimitReachedEmail(any(), any());
    }
```

- [ ] **Step 4: Rodar suite completa**

```bash
cd errly-backend && mvn test -pl . -Dtest=SubscriptionEnforcementIT -q
```

Expected: 4 testes PASS.

- [ ] **Step 5: Commit**

```bash
git add errly-backend/src/test/java/io/errly/backend/integration/SubscriptionEnforcementIT.java
git commit -m "Add integration tests for subscription limit blocking and email dedup"
```

---

## Task 5: SubscriptionResetIT

**Files:**
- Create: `errly-backend/src/test/java/io/errly/backend/integration/SubscriptionResetIT.java`

- [ ] **Step 1: Escrever `SubscriptionResetIT` completo**

```java
package io.errly.backend.integration;

import io.errly.backend.application.usecase.subscription.ResetSubscriptionPeriodsUseCase;
import io.errly.backend.domain.Plan;
import io.errly.backend.domain.Subscription;
import io.errly.backend.domain.SubscriptionStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class SubscriptionResetIT extends IntegrationTestBase {

    @Autowired
    ResetSubscriptionPeriodsUseCase resetSubscriptionPeriods;

    private Subscription createExpiredSubscription(LocalDate periodEnd, long errorCount) {
        Subscription sub = new Subscription();
        sub.setUserId("user-reset-" + System.nanoTime());
        sub.setPlan(Plan.FREE);
        sub.setStatus(SubscriptionStatus.ACTIVE);
        sub.setBillingAnchorDay(periodEnd.getDayOfMonth());
        sub.setCurrentPeriodStart(periodEnd.minusMonths(1));
        sub.setCurrentPeriodEnd(periodEnd);
        sub.setErrorCountCurrentPeriod(errorCount);
        sub.setWarningEmailSent(true);
        sub.setLimitEmailSent(true);
        return subscriptionRepository.save(sub);
    }

    @Test
    void resetsExpiredPeriod() {
        LocalDate yesterday = LocalDate.now().minusDays(1);
        Subscription sub = createExpiredSubscription(yesterday, 4500L);

        resetSubscriptionPeriods.execute(new ResetSubscriptionPeriodsUseCase.Input(LocalDate.now()));

        Subscription updated = subscriptionRepository.findByUserId(sub.getUserId()).orElseThrow();
        assertThat(updated.getErrorCountCurrentPeriod()).isZero();
        assertThat(updated.isWarningEmailSent()).isFalse();
        assertThat(updated.isLimitEmailSent()).isFalse();
        assertThat(updated.getCurrentPeriodStart()).isEqualTo(yesterday);
        assertThat(updated.getCurrentPeriodEnd()).isEqualTo(yesterday.plusMonths(1).withDayOfMonth(yesterday.getDayOfMonth()));
    }

    @Test
    void doesNotResetActivePeriod() {
        LocalDate tomorrow = LocalDate.now().plusDays(1);
        Subscription sub = createExpiredSubscription(tomorrow, 1000L);

        resetSubscriptionPeriods.execute(new ResetSubscriptionPeriodsUseCase.Input(LocalDate.now()));

        Subscription unchanged = subscriptionRepository.findByUserId(sub.getUserId()).orElseThrow();
        assertThat(unchanged.getErrorCountCurrentPeriod()).isEqualTo(1000L);
        assertThat(unchanged.isWarningEmailSent()).isTrue();
    }
}
```

- [ ] **Step 2: Rodar suite**

```bash
cd errly-backend && mvn test -pl . -Dtest=SubscriptionResetIT -q
```

Expected: 2 testes PASS.

- [ ] **Step 3: Commit**

```bash
git add errly-backend/src/test/java/io/errly/backend/integration/SubscriptionResetIT.java
git commit -m "Add integration tests for subscription period reset"
```

---

## Task 6: DashboardBannerTest

**Files:**
- Create: `errly-backend/src/test/java/io/errly/backend/controllers/DashboardBannerTest.java`

- [ ] **Step 1: Escrever `DashboardBannerTest` completo**

```java
package io.errly.backend.controllers;

import io.errly.backend.application.usecase.dashboard.GetDashboardUseCase;
import io.errly.backend.application.usecase.dashboard.GetErrorDetailUseCase;
import io.errly.backend.domain.Plan;
import io.errly.backend.domain.Subscription;
import io.errly.backend.domain.SubscriptionStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.Collections;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(DashboardController.class)
class DashboardBannerTest {

    @Autowired
    MockMvc mockMvc;

    @MockBean
    GetDashboardUseCase getDashboardUseCase;

    @MockBean
    GetErrorDetailUseCase getErrorDetailUseCase;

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

    @Test
    @WithMockUser(username = "user@example.com")
    void showsRedBannerAt100Percent() throws Exception {
        Subscription sub = buildSubscription(Plan.FREE, 5000L);
        when(getDashboardUseCase.execute(any())).thenReturn(
            new GetDashboardUseCase.Output(sub, 5000L, 100, Collections.emptyList(), Collections.emptyList(), null)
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
            new GetDashboardUseCase.Output(sub, 5000L, 80, Collections.emptyList(), Collections.emptyList(), null)
        );

        mockMvc.perform(get("/dashboard"))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("You&#39;ve used")));
    }

    @Test
    @WithMockUser(username = "user@example.com")
    void noLimitBannerForBusiness() throws Exception {
        Subscription sub = buildSubscription(Plan.BUSINESS, 999999L);
        when(getDashboardUseCase.execute(any())).thenReturn(
            new GetDashboardUseCase.Output(sub, Long.MAX_VALUE, 0, Collections.emptyList(), Collections.emptyList(), null)
        );

        mockMvc.perform(get("/dashboard"))
            .andExpect(status().isOk())
            .andExpect(content().string(not(containsString("Monthly error limit reached"))))
            .andExpect(content().string(not(containsString("You&#39;ve used"))));
    }
}
```

- [ ] **Step 2: Rodar suite**

```bash
cd errly-backend && mvn test -pl . -Dtest=DashboardBannerTest -q
```

Expected: 3 testes PASS.

- [ ] **Step 3: Rodar todos os testes para verificar que nada quebrou**

```bash
cd errly-backend && mvn test -q
```

Expected: BUILD SUCCESS, todos os testes passando.

- [ ] **Step 4: Commit**

```bash
git add errly-backend/src/test/java/io/errly/backend/controllers/DashboardBannerTest.java
git commit -m "Add WebMvcTest for dashboard subscription banners"
```

---

## Self-Review

**Spec coverage:**
- [x] Contador incrementa no banco → Task 3 `counterIncrements`
- [x] Limite FREE bloqueia + flag no banco → Task 4 `limitBlocksIngestingAndSetsFlag`
- [x] Email não reenviado → Task 4 `limitEmailNotResentIfAlreadySent`
- [x] Warning flag em 80% → Task 3 `warningFlagPersistedAt80Percent`
- [x] Reset zera contador e flags → Task 5 `resetsExpiredPeriod`
- [x] Assinatura ativa não resetada → Task 5 `doesNotResetActivePeriod`
- [x] Banner vermelho 100% → Task 6 `showsRedBannerAt100Percent`
- [x] Banner amarelo 80% → Task 6 `showsYellowBannerAt80Percent`
- [x] Sem banner BUSINESS → Task 6 `noLimitBannerForBusiness`

**Placeholder scan:** Nenhum TBD ou seção incompleta.

**Type consistency:** `EnforceSubscriptionLimitUseCase.Input(userId)`, `ResetSubscriptionPeriodsUseCase.Input(asOf)`, `GetDashboardUseCase.Output(sub, planLimit, usagePercent, projects, errors, selectedProjectId)` — todos consistentes com os records definidos no código de produção.

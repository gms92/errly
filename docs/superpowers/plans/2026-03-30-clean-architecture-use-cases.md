# Clean Architecture: Migração para Use Cases — errly-backend

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Migrar o `errly-backend` de services Spring para Clean Architecture com use cases, mantendo cobertura total de testes unitários.

**Architecture:** Cada use case é uma classe com um único método `execute(Input) → Output`, com dependências injetadas via constructor usando interfaces de porta (`domain/port/`). Controllers e boundaries ficam sem lógica de negócio. Infraestrutura (JPA, email, LLM, scheduler) fica isolada em `infrastructure/`.

**Tech Stack:** Java 17+, Spring Boot 3.2, Spring Data JPA, MongoDB (MongoTemplate), JUnit 5, Mockito, Maven

---

## Mapa de Arquivos

### Novos pacotes (criar)
- `io.errly.backend.domain.port` — interfaces de repositório
- `io.errly.backend.application.usecase.auth`
- `io.errly.backend.application.usecase.project`
- `io.errly.backend.application.usecase.ingestion`
- `io.errly.backend.application.usecase.subscription`
- `io.errly.backend.application.usecase.alert`
- `io.errly.backend.application.usecase.dashboard`
- `io.errly.backend.infrastructure.persistence`
- `io.errly.backend.infrastructure.email`
- `io.errly.backend.infrastructure.llm`
- `io.errly.backend.infrastructure.alert`
- `io.errly.backend.infrastructure.scheduler`
- `io.errly.backend.controllers`
- `io.errly.backend.boundaries`

### Convenção de paths
- Sources: `errly-backend/src/main/java/io/errly/backend/`
- Tests: `errly-backend/src/test/java/io/errly/backend/`

---

## Task 1: Criar portas de domínio (`domain/port/`)

**Files:**
- Create: `domain/port/UserRepositoryPort.java`
- Create: `domain/port/ProjectRepositoryPort.java`
- Create: `domain/port/ErrorDocumentRepositoryPort.java`
- Create: `domain/port/SubscriptionRepositoryPort.java`
- Create: `domain/port/ApiKeyRepositoryPort.java`

- [ ] **Step 1: Criar `UserRepositoryPort`**

```java
// src/main/java/io/errly/backend/domain/port/UserRepositoryPort.java
package io.errly.backend.domain.port;

import io.errly.backend.domain.User;
import java.util.Optional;

public interface UserRepositoryPort {
    Optional<User> findByEmail(String email);
    User save(User user);
}
```

- [ ] **Step 2: Criar `ProjectRepositoryPort`**

```java
// src/main/java/io/errly/backend/domain/port/ProjectRepositoryPort.java
package io.errly.backend.domain.port;

import io.errly.backend.domain.Project;
import java.util.List;
import java.util.Optional;

public interface ProjectRepositoryPort {
    Project save(Project project);
    List<Project> findByUserId(String userId);
    Optional<Project> findById(String id);
}
```

- [ ] **Step 3: Criar `ErrorDocumentRepositoryPort`**

```java
// src/main/java/io/errly/backend/domain/port/ErrorDocumentRepositoryPort.java
package io.errly.backend.domain.port;

import io.errly.backend.domain.ErrorDocument;
import java.util.List;
import java.util.Optional;

public interface ErrorDocumentRepositoryPort {
    Optional<ErrorDocument> findById(String id);
    Optional<ErrorDocument> findByProjectIdAndTopClassAndTopMethodAndTopLine(String projectId, String topClass, String topMethod, int topLine);
    List<ErrorDocument> findByProjectIdOrderByLastSeenAtDesc(String projectId);
    ErrorDocument save(ErrorDocument errorDocument);
}
```

- [ ] **Step 4: Criar `SubscriptionRepositoryPort`**

```java
// src/main/java/io/errly/backend/domain/port/SubscriptionRepositoryPort.java
package io.errly.backend.domain.port;

import io.errly.backend.domain.Subscription;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface SubscriptionRepositoryPort {
    Optional<Subscription> findByUserId(String userId);
    Subscription save(Subscription subscription);
    List<Subscription> findExpiredSubscriptions(LocalDate asOf);
}
```

- [ ] **Step 5: Criar `ApiKeyRepositoryPort`**

```java
// src/main/java/io/errly/backend/domain/port/ApiKeyRepositoryPort.java
package io.errly.backend.domain.port;

import io.errly.backend.domain.ApiKey;
import java.util.Optional;

public interface ApiKeyRepositoryPort {
    ApiKey save(ApiKey apiKey);
    Optional<ApiKey> findByKeyPrefix(String keyPrefix);
    Optional<ApiKey> findByKeyHash(String keyHash);
}
```

- [ ] **Step 6: Criar `LlmServicePort` em `domain/port/`**

```java
// src/main/java/io/errly/backend/domain/port/LlmServicePort.java
package io.errly.backend.domain.port;

import io.errly.backend.domain.ErrorDocument;
import java.util.List;

public interface LlmServicePort {
    String analyze(ErrorDocument error);
    default String analyzeBodyPattern(List<String> bodies) { return null; }
}
```

- [ ] **Step 7: Commit**

```bash
git add src/main/java/io/errly/backend/domain/port/
git commit -m "Add domain port interfaces"
```

---

## Task 2: Criar implementações JPA das portas (`infrastructure/persistence/`)

**Files:**
- Create: `infrastructure/persistence/JpaUserRepository.java`
- Create: `infrastructure/persistence/JpaProjectRepository.java`
- Create: `infrastructure/persistence/JpaErrorDocumentRepository.java`
- Create: `infrastructure/persistence/JpaSubscriptionRepository.java`
- Create: `infrastructure/persistence/JpaApiKeyRepository.java`
- Modify: `repository/UserRepository.java` (manter existente, apenas adicionar métodos que faltam se necessário)

> **Nota:** Os Spring Data repositories existentes em `repository/` continuam como estão. As classes `Jpa*` são adaptadores que os envolvem implementando as portas do domínio.

- [ ] **Step 1: Criar `JpaUserRepository`**

```java
// src/main/java/io/errly/backend/infrastructure/persistence/JpaUserRepository.java
package io.errly.backend.infrastructure.persistence;

import io.errly.backend.domain.User;
import io.errly.backend.domain.port.UserRepositoryPort;
import io.errly.backend.repository.UserRepository;
import org.springframework.stereotype.Repository;
import java.util.Optional;

@Repository
public class JpaUserRepository implements UserRepositoryPort {

    private final UserRepository springRepo;

    public JpaUserRepository(UserRepository springRepo) {
        this.springRepo = springRepo;
    }

    @Override
    public Optional<User> findByEmail(String email) {
        return springRepo.findByEmail(email);
    }

    @Override
    public User save(User user) {
        return springRepo.save(user);
    }
}
```

- [ ] **Step 2: Criar `JpaProjectRepository`**

```java
// src/main/java/io/errly/backend/infrastructure/persistence/JpaProjectRepository.java
package io.errly.backend.infrastructure.persistence;

import io.errly.backend.domain.Project;
import io.errly.backend.domain.port.ProjectRepositoryPort;
import io.errly.backend.repository.ProjectRepository;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;

@Repository
public class JpaProjectRepository implements ProjectRepositoryPort {

    private final ProjectRepository springRepo;

    public JpaProjectRepository(ProjectRepository springRepo) {
        this.springRepo = springRepo;
    }

    @Override
    public Project save(Project project) {
        return springRepo.save(project);
    }

    @Override
    public List<Project> findByUserId(String userId) {
        return springRepo.findByUserId(userId);
    }

    @Override
    public Optional<Project> findById(String id) {
        return springRepo.findById(id);
    }
}
```

- [ ] **Step 3: Criar `JpaErrorDocumentRepository`**

```java
// src/main/java/io/errly/backend/infrastructure/persistence/JpaErrorDocumentRepository.java
package io.errly.backend.infrastructure.persistence;

import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.port.ErrorDocumentRepositoryPort;
import io.errly.backend.repository.ErrorDocumentRepository;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;

@Repository
public class JpaErrorDocumentRepository implements ErrorDocumentRepositoryPort {

    private final ErrorDocumentRepository springRepo;

    public JpaErrorDocumentRepository(ErrorDocumentRepository springRepo) {
        this.springRepo = springRepo;
    }

    @Override
    public Optional<ErrorDocument> findById(String id) {
        return springRepo.findById(id);
    }

    @Override
    public Optional<ErrorDocument> findByProjectIdAndTopClassAndTopMethodAndTopLine(String projectId, String topClass, String topMethod, int topLine) {
        return springRepo.findByProjectIdAndTopClassAndTopMethodAndTopLine(projectId, topClass, topMethod, topLine);
    }

    @Override
    public List<ErrorDocument> findByProjectIdOrderByLastSeenAtDesc(String projectId) {
        return springRepo.findByProjectIdOrderByLastSeenAtDesc(projectId);
    }

    @Override
    public ErrorDocument save(ErrorDocument errorDocument) {
        return springRepo.save(errorDocument);
    }
}
```

- [ ] **Step 4: Criar `JpaSubscriptionRepository`**

```java
// src/main/java/io/errly/backend/infrastructure/persistence/JpaSubscriptionRepository.java
package io.errly.backend.infrastructure.persistence;

import io.errly.backend.domain.Subscription;
import io.errly.backend.domain.port.SubscriptionRepositoryPort;
import io.errly.backend.repository.SubscriptionRepository;
import org.springframework.stereotype.Repository;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public class JpaSubscriptionRepository implements SubscriptionRepositoryPort {

    private final SubscriptionRepository springRepo;

    public JpaSubscriptionRepository(SubscriptionRepository springRepo) {
        this.springRepo = springRepo;
    }

    @Override
    public Optional<Subscription> findByUserId(String userId) {
        return springRepo.findByUserId(userId);
    }

    @Override
    public Subscription save(Subscription subscription) {
        return springRepo.save(subscription);
    }

    @Override
    public List<Subscription> findExpiredSubscriptions(LocalDate asOf) {
        return springRepo.findAllByCurrentPeriodEndLessThanEqual(asOf);
    }
}
```

- [ ] **Step 5: Criar `JpaApiKeyRepository`**

```java
// src/main/java/io/errly/backend/infrastructure/persistence/JpaApiKeyRepository.java
package io.errly.backend.infrastructure.persistence;

import io.errly.backend.domain.ApiKey;
import io.errly.backend.domain.port.ApiKeyRepositoryPort;
import io.errly.backend.repository.ApiKeyRepository;
import org.springframework.stereotype.Repository;
import java.util.List;

@Repository
public class JpaApiKeyRepository implements ApiKeyRepositoryPort {

    private final ApiKeyRepository springRepo;

    public JpaApiKeyRepository(ApiKeyRepository springRepo) {
        this.springRepo = springRepo;
    }

    @Override
    public ApiKey save(ApiKey apiKey) {
        return springRepo.save(apiKey);
    }

    @Override
    public Optional<ApiKey> findByKeyPrefix(String keyPrefix) {
        return springRepo.findByKeyPrefix(keyPrefix);
    }

    @Override
    public Optional<ApiKey> findByKeyHash(String keyHash) {
        return springRepo.findByKeyHash(keyHash);
    }
}
```

- [ ] **Step 6: Commit**

```bash
git add src/main/java/io/errly/backend/infrastructure/persistence/
git commit -m "Add JPA adapter implementations for domain ports"
```

---

## Task 3: Mover infraestrutura de suporte

**Files:**
- Create: `infrastructure/email/EmailService.java` (mover de `service/EmailService.java`)
- Create: `infrastructure/llm/StubLlmService.java` (mover de `service/StubLlmService.java`, implementar `LlmServicePort`)
- Create: `infrastructure/alert/AlertRateLimiter.java` (mover de `service/AlertRateLimiter.java`)
- Create: `infrastructure/scheduler/SubscriptionResetScheduler.java` (extrair scheduler de `service/SubscriptionResetService.java`)

> **Nota:** Não deletar os originals em `service/` ainda — isso será feito na Task final de limpeza após todos os use cases estarem funcionando e testes verdes.

- [ ] **Step 1: Criar `infrastructure/email/EmailService.java`**

Copie o conteúdo de `service/EmailService.java` alterando apenas o pacote:

```java
// src/main/java/io/errly/backend/infrastructure/email/EmailService.java
package io.errly.backend.infrastructure.email;
// (restante do conteúdo idêntico ao service/EmailService.java)
```

- [ ] **Step 2: Criar `infrastructure/llm/StubLlmService.java`**

```java
// src/main/java/io/errly/backend/infrastructure/llm/StubLlmService.java
package io.errly.backend.infrastructure.llm;

import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.port.LlmServicePort;
import org.springframework.stereotype.Component;
import java.util.List;

@Component
public class StubLlmService implements LlmServicePort {

    @Override
    public String analyze(ErrorDocument error) {
        return "Stub analysis for: " + error.getExceptionClass() + " - wire up a real LLM service.";
    }

    @Override
    public String analyzeBodyPattern(List<String> bodies) {
        return "Body pattern analysis unavailable - wire up a real LLM service.";
    }
}
```

- [ ] **Step 3: Criar `infrastructure/alert/AlertRateLimiter.java`**

Copie o conteúdo de `service/AlertRateLimiter.java` alterando apenas o pacote:

```java
// src/main/java/io/errly/backend/infrastructure/alert/AlertRateLimiter.java
package io.errly.backend.infrastructure.alert;
// (restante do conteúdo idêntico ao service/AlertRateLimiter.java)
```

- [ ] **Step 5: Mover `PlanLimits` para `domain/`**

Copie `service/PlanLimits.java` para `domain/PlanLimits.java` alterando apenas o pacote:

```java
// src/main/java/io/errly/backend/domain/PlanLimits.java
package io.errly.backend.domain;
// (restante do conteúdo idêntico ao service/PlanLimits.java)
```

- [ ] **Step 6: Commit**

```bash
git add src/main/java/io/errly/backend/infrastructure/
git add src/main/java/io/errly/backend/domain/PlanLimits.java
git commit -m "Move supporting infrastructure and PlanLimits to correct packages"
```

---

## Task 4: Use case `RegisterUserUseCase` + testes

**Files:**
- Create: `application/usecase/auth/RegisterUserUseCase.java`
- Modify: `test/.../service/AuthServiceTest.java` → migrar testes de registro para `test/.../application/usecase/auth/RegisterUserUseCaseTest.java`

- [ ] **Step 1: Escrever o teste (ainda deve falhar)**

```java
// src/test/java/io/errly/backend/application/usecase/auth/RegisterUserUseCaseTest.java
package io.errly.backend.application.usecase.auth;

import io.errly.backend.domain.Subscription;
import io.errly.backend.domain.User;
import io.errly.backend.domain.port.SubscriptionRepositoryPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

class RegisterUserUseCaseTest {

    UserRepositoryPort userRepo;
    SubscriptionRepositoryPort subscriptionRepo;
    BCryptPasswordEncoder encoder;
    RegisterUserUseCase useCase;

    @BeforeEach
    void setUp() {
        userRepo = mock(UserRepositoryPort.class);
        subscriptionRepo = mock(SubscriptionRepositoryPort.class);
        encoder = new BCryptPasswordEncoder();
        useCase = new RegisterUserUseCase(userRepo, subscriptionRepo, encoder);
        when(userRepo.save(any())).thenAnswer(i -> i.getArgument(0));
        when(subscriptionRepo.save(any())).thenAnswer(i -> i.getArgument(0));
    }

    @Test
    void registersNewUser() {
        when(userRepo.findByEmail("a@b.com")).thenReturn(Optional.empty());

        var output = useCase.execute(new RegisterUserUseCase.Input("a@b.com", "secret"));

        verify(userRepo).save(argThat(u -> u.getEmail().equals("a@b.com")));
        assert output.email().equals("a@b.com");
    }

    @Test
    void rejectsRegisterWhenEmailTaken() {
        when(userRepo.findByEmail("a@b.com")).thenReturn(Optional.of(new User()));

        assertThatThrownBy(() -> useCase.execute(new RegisterUserUseCase.Input("a@b.com", "secret")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void createsFreePlanSubscriptionOnRegister() {
        when(userRepo.findByEmail("a@b.com")).thenReturn(Optional.empty());

        useCase.execute(new RegisterUserUseCase.Input("a@b.com", "secret"));

        verify(subscriptionRepo).save(argThat(s ->
                s.getPlan().name().equals("FREE") &&
                s.getErrorCount() == 0 &&
                s.getPeriodEnd() != null
        ));
    }
}
```

- [ ] **Step 2: Rodar o teste para confirmar que falha**

```bash
cd errly-backend && mvn test -pl . -Dtest=RegisterUserUseCaseTest -q 2>&1 | tail -20
```
Expected: FAIL com "class not found" ou compilação falhando.

- [ ] **Step 3: Criar `RegisterUserUseCase`**

```java
// src/main/java/io/errly/backend/application/usecase/auth/RegisterUserUseCase.java
package io.errly.backend.application.usecase.auth;

import io.errly.backend.domain.Plan;
import io.errly.backend.domain.Subscription;
import io.errly.backend.domain.SubscriptionStatus;
import io.errly.backend.domain.User;
import io.errly.backend.domain.port.SubscriptionRepositoryPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

@Component
public class RegisterUserUseCase {

    private final UserRepositoryPort userRepository;
    private final SubscriptionRepositoryPort subscriptionRepository;
    private final BCryptPasswordEncoder encoder;

    public RegisterUserUseCase(UserRepositoryPort userRepository,
                               SubscriptionRepositoryPort subscriptionRepository,
                               BCryptPasswordEncoder encoder) {
        this.userRepository = userRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.encoder = encoder;
    }

    public record Input(String email, String password) {}
    public record Output(String userId, String email) {}

    public Output execute(Input input) {
        userRepository.findByEmail(input.email()).ifPresent(u -> {
            throw new IllegalArgumentException("Email already in use: " + input.email());
        });

        User user = new User();
        user.setEmail(input.email());
        user.setPassword(encoder.encode(input.password()));
        User saved = userRepository.save(user);

        LocalDate now = LocalDate.now();
        Subscription subscription = new Subscription();
        subscription.setUserId(saved.getId());
        subscription.setPlan(Plan.FREE);
        subscription.setStatus(SubscriptionStatus.ACTIVE);
        subscription.setErrorCount(0);
        subscription.setPeriodStart(now);
        subscription.setPeriodEnd(now.plusMonths(1));
        subscription.setBillingAnchorDay(now.getDayOfMonth());
        subscriptionRepository.save(subscription);

        return new Output(saved.getId(), saved.getEmail());
    }
}
```

- [ ] **Step 4: Rodar os testes para confirmar que passam**

```bash
cd errly-backend && mvn test -pl . -Dtest=RegisterUserUseCaseTest -q 2>&1 | tail -20
```
Expected: BUILD SUCCESS, 3 tests passing.

- [ ] **Step 5: Commit**

```bash
git add src/main/java/io/errly/backend/application/usecase/auth/RegisterUserUseCase.java
git add src/test/java/io/errly/backend/application/usecase/auth/RegisterUserUseCaseTest.java
git commit -m "Add RegisterUserUseCase with tests"
```

---

## Task 5: Use case `AuthenticateUserUseCase` + testes

**Files:**
- Create: `application/usecase/auth/AuthenticateUserUseCase.java`
- Create: `test/.../application/usecase/auth/AuthenticateUserUseCaseTest.java`

- [ ] **Step 1: Escrever o teste**

```java
// src/test/java/io/errly/backend/application/usecase/auth/AuthenticateUserUseCaseTest.java
package io.errly.backend.application.usecase.auth;

import io.errly.backend.domain.User;
import io.errly.backend.domain.port.UserRepositoryPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AuthenticateUserUseCaseTest {

    UserRepositoryPort userRepo;
    BCryptPasswordEncoder encoder;
    AuthenticateUserUseCase useCase;

    @BeforeEach
    void setUp() {
        userRepo = mock(UserRepositoryPort.class);
        encoder = new BCryptPasswordEncoder();
        useCase = new AuthenticateUserUseCase(userRepo, encoder);
    }

    @Test
    void authenticatesValidCredentials() {
        User user = new User();
        user.setEmail("a@b.com");
        user.setPassword(encoder.encode("secret"));
        when(userRepo.findByEmail("a@b.com")).thenReturn(Optional.of(user));

        var output = useCase.execute(new AuthenticateUserUseCase.Input("a@b.com", "secret"));

        assertThat(output.email()).isEqualTo("a@b.com");
    }

    @Test
    void rejectsInvalidPassword() {
        User user = new User();
        user.setEmail("a@b.com");
        user.setPassword(encoder.encode("secret"));
        when(userRepo.findByEmail("a@b.com")).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> useCase.execute(new AuthenticateUserUseCase.Input("a@b.com", "wrong")))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
```

- [ ] **Step 2: Rodar o teste para confirmar que falha**

```bash
cd errly-backend && mvn test -pl . -Dtest=AuthenticateUserUseCaseTest -q 2>&1 | tail -20
```
Expected: FAIL.

- [ ] **Step 3: Criar `AuthenticateUserUseCase`**

```java
// src/main/java/io/errly/backend/application/usecase/auth/AuthenticateUserUseCase.java
package io.errly.backend.application.usecase.auth;

import io.errly.backend.domain.User;
import io.errly.backend.domain.port.UserRepositoryPort;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

@Component
public class AuthenticateUserUseCase {

    private final UserRepositoryPort userRepository;
    private final BCryptPasswordEncoder encoder;

    public AuthenticateUserUseCase(UserRepositoryPort userRepository, BCryptPasswordEncoder encoder) {
        this.userRepository = userRepository;
        this.encoder = encoder;
    }

    public record Input(String email, String password) {}
    public record Output(String userId, String email) {}

    public Output execute(Input input) {
        User user = userRepository.findByEmail(input.email())
                .orElseThrow(() -> new IllegalArgumentException("Invalid credentials"));

        if (!encoder.matches(input.password(), user.getPassword())) {
            throw new IllegalArgumentException("Invalid credentials");
        }

        return new Output(user.getId(), user.getEmail());
    }
}
```

- [ ] **Step 4: Rodar os testes**

```bash
cd errly-backend && mvn test -pl . -Dtest=AuthenticateUserUseCaseTest -q 2>&1 | tail -20
```
Expected: BUILD SUCCESS, 2 tests passing.

- [ ] **Step 5: Commit**

```bash
git add src/main/java/io/errly/backend/application/usecase/auth/AuthenticateUserUseCase.java
git add src/test/java/io/errly/backend/application/usecase/auth/AuthenticateUserUseCaseTest.java
git commit -m "Add AuthenticateUserUseCase with tests"
```

---

## Task 6: Use cases `CreateProjectUseCase` e `ListUserProjectsUseCase` + testes

**Files:**
- Create: `application/usecase/project/CreateProjectUseCase.java`
- Create: `application/usecase/project/ListUserProjectsUseCase.java`
- Create: `test/.../application/usecase/project/CreateProjectUseCaseTest.java`
- Create: `test/.../application/usecase/project/ListUserProjectsUseCaseTest.java`

- [ ] **Step 1: Escrever `CreateProjectUseCaseTest`**

```java
// src/test/java/io/errly/backend/application/usecase/project/CreateProjectUseCaseTest.java
package io.errly.backend.application.usecase.project;

import io.errly.backend.domain.Project;
import io.errly.backend.domain.User;
import io.errly.backend.domain.port.ApiKeyRepositoryPort;
import io.errly.backend.domain.port.ProjectRepositoryPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

class CreateProjectUseCaseTest {

    ProjectRepositoryPort projectRepo;
    ApiKeyRepositoryPort apiKeyRepo;
    BCryptPasswordEncoder encoder;
    CreateProjectUseCase useCase;

    @BeforeEach
    void setUp() {
        projectRepo = mock(ProjectRepositoryPort.class);
        apiKeyRepo = mock(ApiKeyRepositoryPort.class);
        encoder = new BCryptPasswordEncoder();
        useCase = new CreateProjectUseCase(projectRepo, apiKeyRepo, encoder);
        when(projectRepo.save(any())).thenAnswer(i -> i.getArgument(0));
        when(apiKeyRepo.save(any())).thenAnswer(i -> i.getArgument(0));
    }

    @Test
    void createsProjectAndReturnsPlainApiKey() {
        User user = new User();
        user.setId("user-1");

        var output = useCase.execute(new CreateProjectUseCase.Input(user, "My Project"));

        assertThat(output.plainApiKey()).hasSize(36); // UUID
    }

    @Test
    void savesProjectWithCorrectUserAndName() {
        User user = new User();
        user.setId("user-1");

        useCase.execute(new CreateProjectUseCase.Input(user, "My Project"));

        verify(projectRepo).save(argThat(p ->
                p.getUserId().equals("user-1") && p.getName().equals("My Project")
        ));
    }

    @Test
    void storesHashedApiKey() {
        User user = new User();
        user.setId("user-1");

        var output = useCase.execute(new CreateProjectUseCase.Input(user, "My Project"));

        verify(apiKeyRepo).save(argThat(k ->
                k.getKeyPrefix().equals(output.plainApiKey().substring(0, 8)) &&
                encoder.matches(output.plainApiKey(), k.getKeyHash())
        ));
    }
}
```

- [ ] **Step 2: Escrever `ListUserProjectsUseCaseTest`**

```java
// src/test/java/io/errly/backend/application/usecase/project/ListUserProjectsUseCaseTest.java
package io.errly.backend.application.usecase.project;

import io.errly.backend.domain.Project;
import io.errly.backend.domain.port.ProjectRepositoryPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class ListUserProjectsUseCaseTest {

    ProjectRepositoryPort projectRepo;
    ListUserProjectsUseCase useCase;

    @BeforeEach
    void setUp() {
        projectRepo = mock(ProjectRepositoryPort.class);
        useCase = new ListUserProjectsUseCase(projectRepo);
    }

    @Test
    void returnsProjectsForUser() {
        Project p = new Project();
        p.setUserId("user-1");
        when(projectRepo.findByUserId("user-1")).thenReturn(List.of(p));

        var output = useCase.execute(new ListUserProjectsUseCase.Input("user-1"));

        assertThat(output.projects()).hasSize(1);
        assertThat(output.projects().get(0).getUserId()).isEqualTo("user-1");
    }
}
```

- [ ] **Step 3: Rodar os testes para confirmar que falham**

```bash
cd errly-backend && mvn test -pl . -Dtest="CreateProjectUseCaseTest,ListUserProjectsUseCaseTest" -q 2>&1 | tail -20
```
Expected: FAIL.

- [ ] **Step 4: Criar `CreateProjectUseCase`**

```java
// src/main/java/io/errly/backend/application/usecase/project/CreateProjectUseCase.java
package io.errly.backend.application.usecase.project;

import io.errly.backend.domain.ApiKey;
import io.errly.backend.domain.Project;
import io.errly.backend.domain.User;
import io.errly.backend.domain.port.ApiKeyRepositoryPort;
import io.errly.backend.domain.port.ProjectRepositoryPort;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class CreateProjectUseCase {

    private final ProjectRepositoryPort projectRepository;
    private final ApiKeyRepositoryPort apiKeyRepository;
    private final BCryptPasswordEncoder encoder;

    public CreateProjectUseCase(ProjectRepositoryPort projectRepository,
                                ApiKeyRepositoryPort apiKeyRepository,
                                BCryptPasswordEncoder encoder) {
        this.projectRepository = projectRepository;
        this.apiKeyRepository = apiKeyRepository;
        this.encoder = encoder;
    }

    public record Input(User user, String name) {}
    public record Output(String projectId, String plainApiKey) {}

    public Output execute(Input input) {
        Project project = new Project();
        project.setUserId(input.user().getId());
        project.setName(input.name());
        Project saved = projectRepository.save(project);

        String plainKey = UUID.randomUUID().toString();
        String prefix = plainKey.substring(0, 8);

        ApiKey apiKey = new ApiKey();
        apiKey.setProjectId(saved.getId());
        apiKey.setUserId(input.user().getId());
        apiKey.setKeyPrefix(prefix);
        apiKey.setKeyHash(encoder.encode(plainKey));
        apiKeyRepository.save(apiKey);

        return new Output(saved.getId(), plainKey);
    }
}
```

- [ ] **Step 5: Criar `ListUserProjectsUseCase`**

```java
// src/main/java/io/errly/backend/application/usecase/project/ListUserProjectsUseCase.java
package io.errly.backend.application.usecase.project;

import io.errly.backend.domain.Project;
import io.errly.backend.domain.port.ProjectRepositoryPort;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class ListUserProjectsUseCase {

    private final ProjectRepositoryPort projectRepository;

    public ListUserProjectsUseCase(ProjectRepositoryPort projectRepository) {
        this.projectRepository = projectRepository;
    }

    public record Input(String userId) {}
    public record Output(List<Project> projects) {}

    public Output execute(Input input) {
        return new Output(projectRepository.findByUserId(input.userId()));
    }
}
```

- [ ] **Step 6: Rodar os testes**

```bash
cd errly-backend && mvn test -pl . -Dtest="CreateProjectUseCaseTest,ListUserProjectsUseCaseTest" -q 2>&1 | tail -20
```
Expected: BUILD SUCCESS, 4 tests passing.

- [ ] **Step 7: Commit**

```bash
git add src/main/java/io/errly/backend/application/usecase/project/
git add src/test/java/io/errly/backend/application/usecase/project/
git commit -m "Add CreateProjectUseCase and ListUserProjectsUseCase with tests"
```

---

## Task 7: Use case `UpdateAlertSettingsUseCase` + testes

**Files:**
- Create: `application/usecase/project/UpdateAlertSettingsUseCase.java`
- Create: `test/.../application/usecase/project/UpdateAlertSettingsUseCaseTest.java`

> Lógica hoje em `ProjectAlertController`: busca o projeto, valida ownership, atualiza campos, salva.

- [ ] **Step 1: Escrever o teste**

```java
// src/test/java/io/errly/backend/application/usecase/project/UpdateAlertSettingsUseCaseTest.java
package io.errly.backend.application.usecase.project;

import io.errly.backend.domain.Project;
import io.errly.backend.domain.port.ProjectRepositoryPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

class UpdateAlertSettingsUseCaseTest {

    ProjectRepositoryPort projectRepo;
    UpdateAlertSettingsUseCase useCase;

    @BeforeEach
    void setUp() {
        projectRepo = mock(ProjectRepositoryPort.class);
        useCase = new UpdateAlertSettingsUseCase(projectRepo);
        when(projectRepo.save(any())).thenAnswer(i -> i.getArgument(0));
    }

    @Test
    void updatesAlertSettingsWhenOwner() {
        Project project = new Project();
        project.setUserId("user-1");
        when(projectRepo.findById("proj-1")).thenReturn(Optional.of(project));

        useCase.execute(new UpdateAlertSettingsUseCase.Input(
                "proj-1", "user-1", true, List.of("alert@test.com")
        ));

        verify(projectRepo).save(argThat(p ->
                p.isAlertsEnabled() && p.getAlertEmails().contains("alert@test.com")
        ));
    }

    @Test
    void throws403WhenNotOwner() {
        Project project = new Project();
        project.setUserId("user-2");
        when(projectRepo.findById("proj-1")).thenReturn(Optional.of(project));

        assertThatThrownBy(() -> useCase.execute(new UpdateAlertSettingsUseCase.Input(
                "proj-1", "user-1", true, List.of()
        ))).isInstanceOf(SecurityException.class);
    }

    @Test
    void throws404WhenProjectNotFound() {
        when(projectRepo.findById("proj-1")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> useCase.execute(new UpdateAlertSettingsUseCase.Input(
                "proj-1", "user-1", true, List.of()
        ))).isInstanceOf(IllegalArgumentException.class);
    }
}
```

- [ ] **Step 2: Rodar o teste para confirmar que falha**

```bash
cd errly-backend && mvn test -pl . -Dtest=UpdateAlertSettingsUseCaseTest -q 2>&1 | tail -20
```
Expected: FAIL.

- [ ] **Step 3: Criar `UpdateAlertSettingsUseCase`**

```java
// src/main/java/io/errly/backend/application/usecase/project/UpdateAlertSettingsUseCase.java
package io.errly.backend.application.usecase.project;

import io.errly.backend.domain.Project;
import io.errly.backend.domain.port.ProjectRepositoryPort;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class UpdateAlertSettingsUseCase {

    private final ProjectRepositoryPort projectRepository;

    public UpdateAlertSettingsUseCase(ProjectRepositoryPort projectRepository) {
        this.projectRepository = projectRepository;
    }

    public record Input(String projectId, String requestingUserId, boolean alertsEnabled, List<String> alertEmails) {}

    public void execute(Input input) {
        Project project = projectRepository.findById(input.projectId())
                .orElseThrow(() -> new IllegalArgumentException("Project not found: " + input.projectId()));

        if (!project.getUserId().equals(input.requestingUserId())) {
            throw new SecurityException("User does not own this project");
        }

        project.setAlertsEnabled(input.alertsEnabled());
        project.setAlertEmails(input.alertEmails());
        projectRepository.save(project);
    }
}
```

- [ ] **Step 4: Rodar os testes**

```bash
cd errly-backend && mvn test -pl . -Dtest=UpdateAlertSettingsUseCaseTest -q 2>&1 | tail -20
```
Expected: BUILD SUCCESS, 3 tests passing.

- [ ] **Step 5: Commit**

```bash
git add src/main/java/io/errly/backend/application/usecase/project/UpdateAlertSettingsUseCase.java
git add src/test/java/io/errly/backend/application/usecase/project/UpdateAlertSettingsUseCaseTest.java
git commit -m "Add UpdateAlertSettingsUseCase with tests"
```

---

## Task 8: Use case `EnforceSubscriptionLimitUseCase` + testes

**Files:**
- Create: `application/usecase/subscription/EnforceSubscriptionLimitUseCase.java`
- Create: `test/.../application/usecase/subscription/EnforceSubscriptionLimitUseCaseTest.java`

- [ ] **Step 1: Escrever o teste**

```java
// src/test/java/io/errly/backend/application/usecase/subscription/EnforceSubscriptionLimitUseCaseTest.java
package io.errly.backend.application.usecase.subscription;

import io.errly.backend.domain.Plan;
import io.errly.backend.domain.Subscription;
import io.errly.backend.domain.SubscriptionStatus;
import io.errly.backend.domain.port.SubscriptionRepositoryPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import io.errly.backend.exception.ErrorLimitExceededException;
import io.errly.backend.infrastructure.email.EmailService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.task.SyncTaskExecutor;

import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

class EnforceSubscriptionLimitUseCaseTest {

    SubscriptionRepositoryPort subscriptionRepo;
    UserRepositoryPort userRepo;
    EmailService emailService;
    EnforceSubscriptionLimitUseCase useCase;
    Subscription subscription;

    @BeforeEach
    void setUp() {
        subscriptionRepo = mock(SubscriptionRepositoryPort.class);
        userRepo = mock(UserRepositoryPort.class);
        emailService = mock(EmailService.class);
        useCase = new EnforceSubscriptionLimitUseCase(subscriptionRepo, userRepo, emailService, new SyncTaskExecutor());

        subscription = new Subscription();
        subscription.setUserId("user-1");
        subscription.setPlan(Plan.FREE);
        subscription.setStatus(SubscriptionStatus.ACTIVE);
        subscription.setErrorCount(0);
        subscription.setPeriodStart(LocalDate.now().minusDays(1));
        subscription.setPeriodEnd(LocalDate.now().plusMonths(1));
        subscription.setWarningSent(false);
        subscription.setLimitEmailSent(false);

        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(subscription));
        when(subscriptionRepo.save(any())).thenAnswer(i -> i.getArgument(0));
    }

    @Test
    void acceptsErrorWhenBelowLimit() {
        subscription.setErrorCount(100);
        useCase.execute(new EnforceSubscriptionLimitUseCase.Input("user-1"));
        verify(subscriptionRepo).save(argThat(s -> s.getErrorCount() == 101));
    }

    @Test
    void throws429WhenLimitReached() {
        subscription.setErrorCount(5000);
        assertThatThrownBy(() -> useCase.execute(new EnforceSubscriptionLimitUseCase.Input("user-1")))
                .isInstanceOf(ErrorLimitExceededException.class);
    }

    @Test
    void sendsLimitEmailOnceWhenLimitReached() {
        subscription.setErrorCount(4999);
        useCase.execute(new EnforceSubscriptionLimitUseCase.Input("user-1"));
        verify(emailService).sendLimitReachedEmail(any(), any());
    }

    @Test
    void doesNotSendLimitEmailIfAlreadySent() {
        subscription.setErrorCount(4999);
        subscription.setLimitEmailSent(true);
        useCase.execute(new EnforceSubscriptionLimitUseCase.Input("user-1"));
        verify(emailService, never()).sendLimitReachedEmail(any(), any());
    }

    @Test
    void sendsWarningEmailOnceAt80Percent() {
        subscription.setErrorCount(3999); // 4000 after increment = 80% of 5000
        useCase.execute(new EnforceSubscriptionLimitUseCase.Input("user-1"));
        verify(emailService).sendWarningEmail(any(), any());
    }

    @Test
    void doesNotSendWarningEmailIfAlreadySent() {
        subscription.setErrorCount(3999);
        subscription.setWarningSent(true);
        useCase.execute(new EnforceSubscriptionLimitUseCase.Input("user-1"));
        verify(emailService, never()).sendWarningEmail(any(), any());
    }

    @Test
    void businessPlanNeverThrows() {
        subscription.setPlan(Plan.BUSINESS);
        subscription.setErrorCount(Integer.MAX_VALUE);
        useCase.execute(new EnforceSubscriptionLimitUseCase.Input("user-1"));
    }
}
```

- [ ] **Step 2: Rodar o teste para confirmar que falha**

```bash
cd errly-backend && mvn test -pl . -Dtest=EnforceSubscriptionLimitUseCaseTest -q 2>&1 | tail -20
```
Expected: FAIL.

- [ ] **Step 3: Criar `EnforceSubscriptionLimitUseCase`**

```java
// src/main/java/io/errly/backend/application/usecase/subscription/EnforceSubscriptionLimitUseCase.java
package io.errly.backend.application.usecase.subscription;

import io.errly.backend.domain.Plan;
import io.errly.backend.domain.Subscription;
import io.errly.backend.domain.User;
import io.errly.backend.domain.port.SubscriptionRepositoryPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import io.errly.backend.domain.PlanLimits;
import io.errly.backend.exception.ErrorLimitExceededException;
import io.errly.backend.infrastructure.email.EmailService;
import org.springframework.core.task.TaskExecutor;
import org.springframework.stereotype.Component;

@Component
public class EnforceSubscriptionLimitUseCase {

    private final SubscriptionRepositoryPort subscriptionRepository;
    private final UserRepositoryPort userRepository;
    private final EmailService emailService;
    private final TaskExecutor taskExecutor;

    public EnforceSubscriptionLimitUseCase(SubscriptionRepositoryPort subscriptionRepository,
                                           UserRepositoryPort userRepository,
                                           EmailService emailService,
                                           TaskExecutor taskExecutor) {
        this.subscriptionRepository = subscriptionRepository;
        this.userRepository = userRepository;
        this.emailService = emailService;
        this.taskExecutor = taskExecutor;
    }

    public record Input(String userId) {}

    public void execute(Input input) {
        Subscription subscription = subscriptionRepository.findByUserId(input.userId())
                .orElseThrow(() -> new IllegalStateException("No subscription for user: " + input.userId()));

        long limit = PlanLimits.forPlan(subscription.getPlan());
        long newCount = subscription.getErrorCount() + 1;

        if (limit != Long.MAX_VALUE && newCount > limit) {
            throw new ErrorLimitExceededException("Monthly error limit reached for plan: " + subscription.getPlan());
        }

        subscription.setErrorCount(newCount);

        if (limit != Long.MAX_VALUE) {
            long warning = PlanLimits.warningThreshold(limit);
            if (newCount >= limit && !subscription.isLimitEmailSent()) {
                subscription.setLimitEmailSent(true);
                subscriptionRepository.save(subscription);
                taskExecutor.execute(() -> {
                    User user = userRepository.findByEmail(input.userId()).orElse(null);
                    String email = user != null ? user.getEmail() : input.userId();
                    emailService.sendLimitReachedEmail(email, subscription);
                });
                return;
            }
            if (newCount >= warning && !subscription.isWarningSent()) {
                subscription.setWarningSent(true);
                subscriptionRepository.save(subscription);
                taskExecutor.execute(() -> {
                    User user = userRepository.findByEmail(input.userId()).orElse(null);
                    String email = user != null ? user.getEmail() : input.userId();
                    emailService.sendWarningEmail(email, subscription);
                });
                return;
            }
        }

        subscriptionRepository.save(subscription);
    }
}
```

- [ ] **Step 4: Rodar os testes**

```bash
cd errly-backend && mvn test -pl . -Dtest=EnforceSubscriptionLimitUseCaseTest -q 2>&1 | tail -20
```
Expected: BUILD SUCCESS, 7 tests passing.

- [ ] **Step 5: Commit**

```bash
git add src/main/java/io/errly/backend/application/usecase/subscription/EnforceSubscriptionLimitUseCase.java
git add src/test/java/io/errly/backend/application/usecase/subscription/EnforceSubscriptionLimitUseCaseTest.java
git commit -m "Add EnforceSubscriptionLimitUseCase with tests"
```

---

## Task 9: Use case `ResetSubscriptionPeriodsUseCase` + testes

**Files:**
- Create: `application/usecase/subscription/ResetSubscriptionPeriodsUseCase.java`
- Create: `infrastructure/scheduler/SubscriptionResetScheduler.java`
- Create: `test/.../application/usecase/subscription/ResetSubscriptionPeriodsUseCaseTest.java`

- [ ] **Step 1: Escrever o teste**

```java
// src/test/java/io/errly/backend/application/usecase/subscription/ResetSubscriptionPeriodsUseCaseTest.java
package io.errly.backend.application.usecase.subscription;

import io.errly.backend.domain.Subscription;
import io.errly.backend.domain.port.SubscriptionRepositoryPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ResetSubscriptionPeriodsUseCaseTest {

    SubscriptionRepositoryPort subscriptionRepo;
    ResetSubscriptionPeriodsUseCase useCase;

    @BeforeEach
    void setUp() {
        subscriptionRepo = mock(SubscriptionRepositoryPort.class);
        useCase = new ResetSubscriptionPeriodsUseCase(subscriptionRepo);
        when(subscriptionRepo.save(any())).thenAnswer(i -> i.getArgument(0));
    }

    @Test
    void resetsExpiredSubscription() {
        Subscription sub = new Subscription();
        sub.setErrorCount(100);
        sub.setPeriodStart(LocalDate.of(2026, 2, 1));
        sub.setPeriodEnd(LocalDate.of(2026, 3, 1));
        sub.setWarningSent(true);
        sub.setLimitEmailSent(true);
        when(subscriptionRepo.findExpiredSubscriptions(any())).thenReturn(List.of(sub));

        useCase.execute();

        verify(subscriptionRepo).save(argThat(s ->
                s.getErrorCount() == 0 &&
                !s.isWarningSent() &&
                !s.isLimitEmailSent() &&
                s.getPeriodStart().equals(LocalDate.of(2026, 3, 1)) &&
                s.getPeriodEnd().equals(LocalDate.of(2026, 4, 1))
        ));
    }

    @Test
    void handlesDecemberToJanuaryRollover() {
        Subscription sub = new Subscription();
        sub.setErrorCount(50);
        sub.setPeriodStart(LocalDate.of(2025, 12, 1));
        sub.setPeriodEnd(LocalDate.of(2026, 1, 1));
        sub.setWarningSent(false);
        sub.setLimitEmailSent(false);
        when(subscriptionRepo.findExpiredSubscriptions(any())).thenReturn(List.of(sub));

        useCase.execute();

        verify(subscriptionRepo).save(argThat(s ->
                s.getPeriodStart().equals(LocalDate.of(2026, 1, 1)) &&
                s.getPeriodEnd().equals(LocalDate.of(2026, 2, 1))
        ));
    }

    @Test
    void doesNotResetSubscriptionNotYetExpired() {
        when(subscriptionRepo.findExpiredSubscriptions(any())).thenReturn(List.of());

        useCase.execute();

        verify(subscriptionRepo, never()).save(any());
    }
}
```

- [ ] **Step 2: Rodar o teste para confirmar que falha**

```bash
cd errly-backend && mvn test -pl . -Dtest=ResetSubscriptionPeriodsUseCaseTest -q 2>&1 | tail -20
```
Expected: FAIL.

- [ ] **Step 3: Criar `ResetSubscriptionPeriodsUseCase`**

```java
// src/main/java/io/errly/backend/application/usecase/subscription/ResetSubscriptionPeriodsUseCase.java
package io.errly.backend.application.usecase.subscription;

import io.errly.backend.domain.Subscription;
import io.errly.backend.domain.port.SubscriptionRepositoryPort;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;

@Component
public class ResetSubscriptionPeriodsUseCase {

    private final SubscriptionRepositoryPort subscriptionRepository;

    public ResetSubscriptionPeriodsUseCase(SubscriptionRepositoryPort subscriptionRepository) {
        this.subscriptionRepository = subscriptionRepository;
    }

    public void execute() {
        List<Subscription> expired = subscriptionRepository.findExpiredSubscriptions(LocalDate.now());
        for (Subscription sub : expired) {
            LocalDate newStart = sub.getPeriodEnd();
            LocalDate newEnd = newStart.plusMonths(1);
            sub.setPeriodStart(newStart);
            sub.setPeriodEnd(newEnd);
            sub.setErrorCount(0);
            sub.setWarningSent(false);
            sub.setLimitEmailSent(false);
            subscriptionRepository.save(sub);
        }
    }
}
```

- [ ] **Step 4: Criar `SubscriptionResetScheduler` em `infrastructure/scheduler/`**

```java
// src/main/java/io/errly/backend/infrastructure/scheduler/SubscriptionResetScheduler.java
package io.errly.backend.infrastructure.scheduler;

import io.errly.backend.application.usecase.subscription.ResetSubscriptionPeriodsUseCase;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class SubscriptionResetScheduler {

    private final ResetSubscriptionPeriodsUseCase resetUseCase;

    public SubscriptionResetScheduler(ResetSubscriptionPeriodsUseCase resetUseCase) {
        this.resetUseCase = resetUseCase;
    }

    @Scheduled(cron = "0 0 0 * * UTC")
    public void resetExpiredPeriods() {
        resetUseCase.execute();
    }
}
```

- [ ] **Step 5: Rodar os testes**

```bash
cd errly-backend && mvn test -pl . -Dtest=ResetSubscriptionPeriodsUseCaseTest -q 2>&1 | tail -20
```
Expected: BUILD SUCCESS, 3 tests passing.

- [ ] **Step 6: Commit**

```bash
git add src/main/java/io/errly/backend/application/usecase/subscription/ResetSubscriptionPeriodsUseCase.java
git add src/main/java/io/errly/backend/infrastructure/scheduler/SubscriptionResetScheduler.java
git add src/test/java/io/errly/backend/application/usecase/subscription/ResetSubscriptionPeriodsUseCaseTest.java
git commit -m "Add ResetSubscriptionPeriodsUseCase and SubscriptionResetScheduler with tests"
```

---

## Task 10: Use cases de alerta + testes

**Files:**
- Create: `application/usecase/alert/SendNewErrorAlertUseCase.java`
- Create: `application/usecase/alert/SendSpikeAlertUseCase.java`
- Create: `test/.../application/usecase/alert/SendNewErrorAlertUseCaseTest.java`
- Create: `test/.../application/usecase/alert/SendSpikeAlertUseCaseTest.java`

- [ ] **Step 1: Escrever `SendNewErrorAlertUseCaseTest`**

```java
// src/test/java/io/errly/backend/application/usecase/alert/SendNewErrorAlertUseCaseTest.java
package io.errly.backend.application.usecase.alert;

import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.Project;
import io.errly.backend.domain.port.ProjectRepositoryPort;
import io.errly.backend.infrastructure.alert.AlertRateLimiter;
import io.errly.backend.infrastructure.email.EmailService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.mockito.Mockito.*;

class SendNewErrorAlertUseCaseTest {

    ProjectRepositoryPort projectRepo;
    EmailService emailService;
    AlertRateLimiter rateLimiter;
    SendNewErrorAlertUseCase useCase;

    @BeforeEach
    void setUp() {
        projectRepo = mock(ProjectRepositoryPort.class);
        emailService = mock(EmailService.class);
        rateLimiter = mock(AlertRateLimiter.class);
        useCase = new SendNewErrorAlertUseCase(projectRepo, emailService, rateLimiter);
    }

    @Test
    void sendsEmailWhenAlertsEnabled() {
        Project project = new Project();
        project.setAlertsEnabled(true);
        project.setAlertEmails(List.of("a@b.com"));
        when(projectRepo.findById("proj-1")).thenReturn(Optional.of(project));
        when(rateLimiter.tryAcquire("proj-1")).thenReturn(true);

        useCase.execute(new SendNewErrorAlertUseCase.Input("proj-1", new ErrorDocument()));

        verify(emailService).sendNewErrorAlert(eq(project), any());
    }

    @Test
    void doesNotSendWhenAlertsDisabled() {
        Project project = new Project();
        project.setAlertsEnabled(false);
        when(projectRepo.findById("proj-1")).thenReturn(Optional.of(project));

        useCase.execute(new SendNewErrorAlertUseCase.Input("proj-1", new ErrorDocument()));

        verifyNoInteractions(emailService);
    }

    @Test
    void doesNotSendWhenRateLimitExceeded() {
        Project project = new Project();
        project.setAlertsEnabled(true);
        project.setAlertEmails(List.of("a@b.com"));
        when(projectRepo.findById("proj-1")).thenReturn(Optional.of(project));
        when(rateLimiter.tryAcquire("proj-1")).thenReturn(false);

        useCase.execute(new SendNewErrorAlertUseCase.Input("proj-1", new ErrorDocument()));

        verifyNoInteractions(emailService);
    }
}
```

- [ ] **Step 2: Escrever `SendSpikeAlertUseCaseTest`**

```java
// src/test/java/io/errly/backend/application/usecase/alert/SendSpikeAlertUseCaseTest.java
package io.errly.backend.application.usecase.alert;

import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.Project;
import io.errly.backend.domain.port.ErrorDocumentRepositoryPort;
import io.errly.backend.domain.port.ProjectRepositoryPort;
import io.errly.backend.infrastructure.email.EmailService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import static org.mockito.Mockito.*;

class SendSpikeAlertUseCaseTest {

    ProjectRepositoryPort projectRepo;
    ErrorDocumentRepositoryPort errorRepo;
    EmailService emailService;
    SendSpikeAlertUseCase useCase;

    @BeforeEach
    void setUp() {
        projectRepo = mock(ProjectRepositoryPort.class);
        errorRepo = mock(ErrorDocumentRepositoryPort.class);
        emailService = mock(EmailService.class);
        useCase = new SendSpikeAlertUseCase(projectRepo, errorRepo, emailService);
    }

    @Test
    void sendsEmailWhenNoPreviousAlert() {
        Project project = new Project();
        project.setAlertsEnabled(true);
        project.setAlertEmails(List.of("a@b.com"));
        project.setLastSpikeAlertAt(null);
        when(projectRepo.findById("proj-1")).thenReturn(Optional.of(project));
        when(projectRepo.save(any())).thenReturn(project);

        ErrorDocument error = new ErrorDocument();
        error.setHitCount(10);
        error.setLastSeenAt(Instant.now());
        // 5 recent hits to trigger spike
        List<ErrorDocument> recentErrors = List.of(
                errorWithLastSeen(Instant.now().minusSeconds(10)),
                errorWithLastSeen(Instant.now().minusSeconds(20)),
                errorWithLastSeen(Instant.now().minusSeconds(30)),
                errorWithLastSeen(Instant.now().minusSeconds(40)),
                errorWithLastSeen(Instant.now().minusSeconds(50))
        );
        when(errorRepo.findByProjectIdOrderByLastSeenAtDesc("proj-1")).thenReturn(recentErrors);

        useCase.execute(new SendSpikeAlertUseCase.Input("proj-1", error));

        verify(emailService).sendSpikeAlert(eq(project), eq(error));
    }

    @Test
    void doesNotSendWithinCooldown() {
        Project project = new Project();
        project.setAlertsEnabled(true);
        project.setAlertEmails(List.of("a@b.com"));
        project.setLastSpikeAlertAt(Instant.now().minusSeconds(60)); // 1 min ago, within 30min cooldown
        when(projectRepo.findById("proj-1")).thenReturn(Optional.of(project));

        useCase.execute(new SendSpikeAlertUseCase.Input("proj-1", new ErrorDocument()));

        verifyNoInteractions(emailService);
    }

    @Test
    void sendsAfterCooldownExpired() {
        Project project = new Project();
        project.setAlertsEnabled(true);
        project.setAlertEmails(List.of("a@b.com"));
        project.setLastSpikeAlertAt(Instant.now().minus(31, ChronoUnit.MINUTES));
        when(projectRepo.findById("proj-1")).thenReturn(Optional.of(project));
        when(projectRepo.save(any())).thenReturn(project);

        List<ErrorDocument> recentErrors = List.of(
                errorWithLastSeen(Instant.now().minusSeconds(10)),
                errorWithLastSeen(Instant.now().minusSeconds(20)),
                errorWithLastSeen(Instant.now().minusSeconds(30)),
                errorWithLastSeen(Instant.now().minusSeconds(40)),
                errorWithLastSeen(Instant.now().minusSeconds(50))
        );
        when(errorRepo.findByProjectIdOrderByLastSeenAtDesc("proj-1")).thenReturn(recentErrors);

        useCase.execute(new SendSpikeAlertUseCase.Input("proj-1", new ErrorDocument()));

        verify(emailService).sendSpikeAlert(eq(project), any());
    }

    private ErrorDocument errorWithLastSeen(Instant lastSeenAt) {
        ErrorDocument e = new ErrorDocument();
        e.setLastSeenAt(lastSeenAt);
        return e;
    }
}
```

- [ ] **Step 3: Rodar os testes para confirmar que falham**

```bash
cd errly-backend && mvn test -pl . -Dtest="SendNewErrorAlertUseCaseTest,SendSpikeAlertUseCaseTest" -q 2>&1 | tail -20
```
Expected: FAIL.

- [ ] **Step 4: Criar `SendNewErrorAlertUseCase`**

```java
// src/main/java/io/errly/backend/application/usecase/alert/SendNewErrorAlertUseCase.java
package io.errly.backend.application.usecase.alert;

import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.Project;
import io.errly.backend.domain.port.ProjectRepositoryPort;
import io.errly.backend.infrastructure.alert.AlertRateLimiter;
import io.errly.backend.infrastructure.email.EmailService;
import org.springframework.stereotype.Component;

@Component
public class SendNewErrorAlertUseCase {

    private final ProjectRepositoryPort projectRepository;
    private final EmailService emailService;
    private final AlertRateLimiter rateLimiter;

    public SendNewErrorAlertUseCase(ProjectRepositoryPort projectRepository,
                                    EmailService emailService,
                                    AlertRateLimiter rateLimiter) {
        this.projectRepository = projectRepository;
        this.emailService = emailService;
        this.rateLimiter = rateLimiter;
    }

    public record Input(String projectId, ErrorDocument error) {}

    public void execute(Input input) {
        Project project = projectRepository.findById(input.projectId()).orElse(null);
        if (project == null || !project.isAlertsEnabled()) return;
        if (project.getAlertEmails() == null || project.getAlertEmails().isEmpty()) return;
        if (!rateLimiter.tryAcquire(input.projectId())) return;

        emailService.sendNewErrorAlert(project, input.error());
    }
}
```

- [ ] **Step 5: Criar `SendSpikeAlertUseCase`**

```java
// src/main/java/io/errly/backend/application/usecase/alert/SendSpikeAlertUseCase.java
package io.errly.backend.application.usecase.alert;

import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.Project;
import io.errly.backend.domain.port.ErrorDocumentRepositoryPort;
import io.errly.backend.domain.port.ProjectRepositoryPort;
import io.errly.backend.infrastructure.email.EmailService;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Component
public class SendSpikeAlertUseCase {

    private static final int SPIKE_THRESHOLD = 5;
    private static final long COOLDOWN_MINUTES = 30;

    private final ProjectRepositoryPort projectRepository;
    private final ErrorDocumentRepositoryPort errorDocumentRepository;
    private final EmailService emailService;

    public SendSpikeAlertUseCase(ProjectRepositoryPort projectRepository,
                                 ErrorDocumentRepositoryPort errorDocumentRepository,
                                 EmailService emailService) {
        this.projectRepository = projectRepository;
        this.errorDocumentRepository = errorDocumentRepository;
        this.emailService = emailService;
    }

    public record Input(String projectId, ErrorDocument error) {}

    public void execute(Input input) {
        Project project = projectRepository.findById(input.projectId()).orElse(null);
        if (project == null || !project.isAlertsEnabled()) return;
        if (project.getAlertEmails() == null || project.getAlertEmails().isEmpty()) return;

        Instant lastAlert = project.getLastSpikeAlertAt();
        if (lastAlert != null && lastAlert.isAfter(Instant.now().minus(COOLDOWN_MINUTES, ChronoUnit.MINUTES))) {
            return;
        }

        List<ErrorDocument> recent = errorDocumentRepository.findByProjectIdOrderByLastSeenAtDesc(input.projectId());
        Instant threshold = Instant.now().minus(5, ChronoUnit.MINUTES);
        long recentCount = recent.stream()
                .filter(e -> e.getLastSeenAt() != null && e.getLastSeenAt().isAfter(threshold))
                .count();

        if (recentCount < SPIKE_THRESHOLD) return;

        project.setLastSpikeAlertAt(Instant.now());
        projectRepository.save(project);
        emailService.sendSpikeAlert(project, input.error());
    }
}
```

- [ ] **Step 6: Rodar os testes**

```bash
cd errly-backend && mvn test -pl . -Dtest="SendNewErrorAlertUseCaseTest,SendSpikeAlertUseCaseTest" -q 2>&1 | tail -20
```
Expected: BUILD SUCCESS, 6 tests passing.

- [ ] **Step 7: Commit**

```bash
git add src/main/java/io/errly/backend/application/usecase/alert/
git add src/test/java/io/errly/backend/application/usecase/alert/
git commit -m "Add SendNewErrorAlertUseCase and SendSpikeAlertUseCase with tests"
```

---

## Task 11: Use case `IngestErrorUseCase` + testes

**Files:**
- Create: `application/usecase/ingestion/IngestErrorUseCase.java`
- Create: `test/.../application/usecase/ingestion/IngestErrorUseCaseTest.java`

- [ ] **Step 1: Escrever o teste**

```java
// src/test/java/io/errly/backend/application/usecase/ingestion/IngestErrorUseCaseTest.java
package io.errly.backend.application.usecase.ingestion;

import io.errly.backend.application.usecase.alert.SendNewErrorAlertUseCase;
import io.errly.backend.application.usecase.alert.SendSpikeAlertUseCase;
import io.errly.backend.application.usecase.subscription.EnforceSubscriptionLimitUseCase;
import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.Plan;
import io.errly.backend.domain.port.ErrorDocumentRepositoryPort;
import io.errly.backend.domain.port.LlmServicePort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.task.SyncTaskExecutor;
import org.springframework.data.mongodb.core.MongoTemplate;

import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

class IngestErrorUseCaseTest {

    ErrorDocumentRepositoryPort errorRepo;
    LlmServicePort llm;
    MongoTemplate mongoTemplate;
    SendNewErrorAlertUseCase sendNewErrorAlert;
    SendSpikeAlertUseCase sendSpikeAlert;
    EnforceSubscriptionLimitUseCase enforceLimit;
    IngestErrorUseCase useCase;

    @BeforeEach
    void setUp() {
        errorRepo = mock(ErrorDocumentRepositoryPort.class);
        llm = mock(LlmServicePort.class);
        mongoTemplate = mock(MongoTemplate.class);
        sendNewErrorAlert = mock(SendNewErrorAlertUseCase.class);
        sendSpikeAlert = mock(SendSpikeAlertUseCase.class);
        enforceLimit = mock(EnforceSubscriptionLimitUseCase.class);
        useCase = new IngestErrorUseCase(errorRepo, llm, mongoTemplate, sendNewErrorAlert, sendSpikeAlert, enforceLimit, new SyncTaskExecutor());

        when(errorRepo.save(any())).thenAnswer(i -> i.getArgument(0));
        when(llm.analyze(any())).thenReturn("stub analysis");
    }

    @Test
    void createsNewErrorOnFirstOccurrence() {
        when(errorRepo.findByProjectIdAndTopClassAndTopMethodAndTopLine(any(), any(), any(), anyInt())).thenReturn(Optional.empty());

        Map<String, Object> payload = Map.of("exceptionClass", "NullPointerException", "message", "NPE");
        var output = useCase.execute(new IngestErrorUseCase.Input("proj-1", "user-1", Plan.FREE, payload));

        verify(errorRepo).save(argThat(e -> e.getExceptionClass().equals("NullPointerException")));
        assertThat(output.errorDocument()).isNotNull();
    }

    @Test
    void incrementsCountOnRepeatedError() {
        ErrorDocument existing = new ErrorDocument();
        existing.setHitCount(3);
        existing.setExceptionClass("NullPointerException");
        when(errorRepo.findByProjectIdAndTopClassAndTopMethodAndTopLine(any(), any(), any(), anyInt())).thenReturn(Optional.of(existing));

        useCase.execute(new IngestErrorUseCase.Input("proj-1", "user-1", Plan.FREE,
                Map.of("exceptionClass", "NullPointerException", "message", "NPE")));

        verify(errorRepo).save(argThat(e -> e.getHitCount() == 4));
    }

    @Test
    void setsFirstAndLastSeenAt() {
        when(errorRepo.findByProjectIdAndTopClassAndTopMethodAndTopLine(any(), any(), any(), anyInt())).thenReturn(Optional.empty());

        useCase.execute(new IngestErrorUseCase.Input("proj-1", "user-1", Plan.FREE,
                Map.of("exceptionClass", "RuntimeException", "message", "error")));

        verify(errorRepo).save(argThat(e -> e.getFirstSeenAt() != null && e.getLastSeenAt() != null));
    }

    @Test
    void suppressesAlertsForFreePlan() {
        when(errorRepo.findByProjectIdAndTopClassAndTopMethodAndTopLine(any(), any(), any(), anyInt())).thenReturn(Optional.empty());

        useCase.execute(new IngestErrorUseCase.Input("proj-1", "user-1", Plan.FREE,
                Map.of("exceptionClass", "RuntimeException", "message", "error")));

        verifyNoInteractions(sendNewErrorAlert);
        verifyNoInteractions(sendSpikeAlert);
    }

    @Test
    void sendsAlertsForProPlan() {
        when(errorRepo.findByProjectIdAndTopClassAndTopMethodAndTopLine(any(), any(), any(), anyInt())).thenReturn(Optional.empty());

        useCase.execute(new IngestErrorUseCase.Input("proj-1", "user-1", Plan.PRO,
                Map.of("exceptionClass", "RuntimeException", "message", "error")));

        verify(sendNewErrorAlert).execute(any());
        verify(sendSpikeAlert).execute(any());
    }
}
```

- [ ] **Step 2: Rodar o teste para confirmar que falha**

```bash
cd errly-backend && mvn test -pl . -Dtest=IngestErrorUseCaseTest -q 2>&1 | tail -20
```
Expected: FAIL.

- [ ] **Step 3: Criar `IngestErrorUseCase`**

```java
// src/main/java/io/errly/backend/application/usecase/ingestion/IngestErrorUseCase.java
package io.errly.backend.application.usecase.ingestion;

import io.errly.backend.application.usecase.alert.SendNewErrorAlertUseCase;
import io.errly.backend.application.usecase.alert.SendSpikeAlertUseCase;
import io.errly.backend.application.usecase.subscription.EnforceSubscriptionLimitUseCase;
import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.Plan;
import io.errly.backend.domain.port.ErrorDocumentRepositoryPort;
import io.errly.backend.domain.port.LlmServicePort;
import org.springframework.core.task.TaskExecutor;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Component
public class IngestErrorUseCase {

    private static final int MAX_BODY_WINDOW = 5;

    private final ErrorDocumentRepositoryPort errorDocumentRepository;
    private final LlmServicePort llmService;
    private final MongoTemplate mongoTemplate;
    private final SendNewErrorAlertUseCase sendNewErrorAlert;
    private final SendSpikeAlertUseCase sendSpikeAlert;
    private final EnforceSubscriptionLimitUseCase enforceSubscriptionLimit;
    private final TaskExecutor taskExecutor;

    public IngestErrorUseCase(ErrorDocumentRepositoryPort errorDocumentRepository,
                              LlmServicePort llmService,
                              MongoTemplate mongoTemplate,
                              SendNewErrorAlertUseCase sendNewErrorAlert,
                              SendSpikeAlertUseCase sendSpikeAlert,
                              EnforceSubscriptionLimitUseCase enforceSubscriptionLimit,
                              TaskExecutor taskExecutor) {
        this.errorDocumentRepository = errorDocumentRepository;
        this.llmService = llmService;
        this.mongoTemplate = mongoTemplate;
        this.sendNewErrorAlert = sendNewErrorAlert;
        this.sendSpikeAlert = sendSpikeAlert;
        this.enforceSubscriptionLimit = enforceSubscriptionLimit;
        this.taskExecutor = taskExecutor;
    }

    public record Input(String projectId, String userId, Plan plan, Map<String, Object> payload) {}
    public record Output(ErrorDocument errorDocument) {}

    public Output execute(Input input) {
        enforceSubscriptionLimit.execute(new EnforceSubscriptionLimitUseCase.Input(input.userId()));

        String exceptionClass = (String) input.payload().getOrDefault("exceptionClass", "UnknownException");
        String message = (String) input.payload().getOrDefault("message", "");
        String topClass = (String) input.payload().get("topClass");
        String topMethod = (String) input.payload().get("topMethod");
        int topLine = input.payload().get("topLine") != null ? ((Number) input.payload().get("topLine")).intValue() : 0;
        String inboundBody = (String) input.payload().get("inboundBody");
        String outboundBody = (String) input.payload().get("outboundBody");

        Optional<ErrorDocument> existing = errorDocumentRepository.findByProjectIdAndTopClassAndTopMethodAndTopLine(
                input.projectId(), topClass, topMethod, topLine);

        ErrorDocument document;
        if (existing.isPresent()) {
            document = existing.get();
            document.setHitCount(document.getHitCount() + 1);
            document.setLastSeenAt(Instant.now());

            String body = outboundBody != null ? outboundBody : inboundBody;
            if (body != null) {
                List<String> bodies = document.getRequestBodies() != null ? new ArrayList<>(document.getRequestBodies()) : new ArrayList<>();
                if (bodies.size() < MAX_BODY_WINDOW) {
                    bodies.add(body);
                    document.setRequestBodies(bodies);
                    mongoTemplate.updateFirst(
                            Query.query(Criteria.where("_id").is(document.getId())),
                            new Update().push("requestBodies", body),
                            ErrorDocument.class
                    );
                    if (bodies.size() == 2) {
                        List<String> bodiesCopy = new ArrayList<>(bodies);
                        taskExecutor.execute(() -> llmService.analyzeBodyPattern(bodiesCopy));
                    }
                }
            } else {
                errorDocumentRepository.save(document);
            }
        } else {
            document = new ErrorDocument();
            document.setProjectId(input.projectId());
            document.setExceptionClass(exceptionClass);
            document.setMessage(message);
            document.setTopClass(topClass);
            document.setTopMethod(topMethod);
            document.setTopLine(topLine);
            document.setHitCount(1);
            document.setFirstSeenAt(Instant.now());
            document.setLastSeenAt(Instant.now());

            if (outboundBody != null) {
                document.setRequestBodies(List.of(outboundBody));
            } else if (inboundBody != null) {
                document.setRequestBodies(List.of(inboundBody));
            }

            ErrorDocument saved = errorDocumentRepository.save(document);
            document = saved;

            ErrorDocument finalDocument = document;
            taskExecutor.execute(() -> {
                String analysis = llmService.analyze(finalDocument);
                finalDocument.setAnalysis(analysis);
                errorDocumentRepository.save(finalDocument);
            });
        }

        if (input.plan() != Plan.FREE) {
            ErrorDocument finalDoc = document;
            sendNewErrorAlert.execute(new SendNewErrorAlertUseCase.Input(input.projectId(), finalDoc));
            sendSpikeAlert.execute(new SendSpikeAlertUseCase.Input(input.projectId(), finalDoc));
        }

        return new Output(document);
    }
}
```

- [ ] **Step 4: Rodar os testes**

```bash
cd errly-backend && mvn test -pl . -Dtest=IngestErrorUseCaseTest -q 2>&1 | tail -20
```
Expected: BUILD SUCCESS, 5 tests passing.

- [ ] **Step 5: Commit**

```bash
git add src/main/java/io/errly/backend/application/usecase/ingestion/IngestErrorUseCase.java
git add src/test/java/io/errly/backend/application/usecase/ingestion/IngestErrorUseCaseTest.java
git commit -m "Add IngestErrorUseCase with tests"
```

---

## Task 12: Use cases de dashboard + testes

**Files:**
- Create: `application/usecase/dashboard/GetDashboardUseCase.java`
- Create: `application/usecase/dashboard/GetErrorDetailUseCase.java`
- Create: `test/.../application/usecase/dashboard/GetDashboardUseCaseTest.java`
- Create: `test/.../application/usecase/dashboard/GetErrorDetailUseCaseTest.java`

- [ ] **Step 1: Escrever `GetDashboardUseCaseTest`**

```java
// src/test/java/io/errly/backend/application/usecase/dashboard/GetDashboardUseCaseTest.java
package io.errly.backend.application.usecase.dashboard;

import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.Plan;
import io.errly.backend.domain.Project;
import io.errly.backend.domain.Subscription;
import io.errly.backend.domain.port.ErrorDocumentRepositoryPort;
import io.errly.backend.domain.port.ProjectRepositoryPort;
import io.errly.backend.domain.port.SubscriptionRepositoryPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class GetDashboardUseCaseTest {

    ProjectRepositoryPort projectRepo;
    ErrorDocumentRepositoryPort errorRepo;
    SubscriptionRepositoryPort subscriptionRepo;
    GetDashboardUseCase useCase;

    @BeforeEach
    void setUp() {
        projectRepo = mock(ProjectRepositoryPort.class);
        errorRepo = mock(ErrorDocumentRepositoryPort.class);
        subscriptionRepo = mock(SubscriptionRepositoryPort.class);
        useCase = new GetDashboardUseCase(projectRepo, errorRepo, subscriptionRepo);
    }

    @Test
    void returnsDashboardDataForUser() {
        Project project = new Project();
        project.setUserId("user-1");

        Subscription sub = new Subscription();
        sub.setUserId("user-1");
        sub.setPlan(Plan.FREE);
        sub.setErrorCount(1000);

        when(projectRepo.findByUserId("user-1")).thenReturn(List.of(project));
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(sub));
        when(errorRepo.findByProjectIdOrderByLastSeenAtDesc(any())).thenReturn(List.of(new ErrorDocument()));

        var output = useCase.execute(new GetDashboardUseCase.Input("user-1", null));

        assertThat(output.projects()).hasSize(1);
        assertThat(output.subscription()).isNotNull();
        assertThat(output.usagePercent()).isGreaterThan(0);
    }
}
```

- [ ] **Step 2: Escrever `GetErrorDetailUseCaseTest`**

```java
// src/test/java/io/errly/backend/application/usecase/dashboard/GetErrorDetailUseCaseTest.java
package io.errly.backend.application.usecase.dashboard;

import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.port.ErrorDocumentRepositoryPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class GetErrorDetailUseCaseTest {

    ErrorDocumentRepositoryPort errorRepo;
    GetErrorDetailUseCase useCase;

    @BeforeEach
    void setUp() {
        errorRepo = mock(ErrorDocumentRepositoryPort.class);
        useCase = new GetErrorDetailUseCase(errorRepo);
    }

    @Test
    void returnsErrorDocument() {
        ErrorDocument doc = new ErrorDocument();
        when(errorRepo.findById("err-1")).thenReturn(Optional.of(doc));

        var output = useCase.execute(new GetErrorDetailUseCase.Input("err-1"));

        assertThat(output.errorDocument()).isSameAs(doc);
    }

    @Test
    void throwsWhenNotFound() {
        when(errorRepo.findById("err-1")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> useCase.execute(new GetErrorDetailUseCase.Input("err-1")))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
```

- [ ] **Step 3: Rodar os testes para confirmar que falham**

```bash
cd errly-backend && mvn test -pl . -Dtest="GetDashboardUseCaseTest,GetErrorDetailUseCaseTest" -q 2>&1 | tail -20
```
Expected: FAIL.

- [ ] **Step 4: Criar `GetDashboardUseCase`**

```java
// src/main/java/io/errly/backend/application/usecase/dashboard/GetDashboardUseCase.java
package io.errly.backend.application.usecase.dashboard;

import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.Project;
import io.errly.backend.domain.Subscription;
import io.errly.backend.domain.port.ErrorDocumentRepositoryPort;
import io.errly.backend.domain.port.ProjectRepositoryPort;
import io.errly.backend.domain.PlanLimits;
import io.errly.backend.domain.port.SubscriptionRepositoryPort;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class GetDashboardUseCase {

    private final ProjectRepositoryPort projectRepository;
    private final ErrorDocumentRepositoryPort errorDocumentRepository;
    private final SubscriptionRepositoryPort subscriptionRepository;

    public GetDashboardUseCase(ProjectRepositoryPort projectRepository,
                               ErrorDocumentRepositoryPort errorDocumentRepository,
                               SubscriptionRepositoryPort subscriptionRepository) {
        this.projectRepository = projectRepository;
        this.errorDocumentRepository = errorDocumentRepository;
        this.subscriptionRepository = subscriptionRepository;
    }

    public record Input(String userId, String selectedProjectId) {}
    public record Output(List<Project> projects, List<ErrorDocument> errors, Subscription subscription, int usagePercent) {}

    public Output execute(Input input) {
        List<Project> projects = projectRepository.findByUserId(input.userId());

        String projectId = input.selectedProjectId() != null
                ? input.selectedProjectId()
                : (projects.isEmpty() ? null : projects.get(0).getId());

        List<ErrorDocument> errors = projectId != null
                ? errorDocumentRepository.findByProjectIdOrderByLastSeenAtDesc(projectId)
                : List.of();

        Subscription subscription = subscriptionRepository.findByUserId(input.userId()).orElse(null);

        int usagePercent = 0;
        if (subscription != null) {
            long limit = PlanLimits.forPlan(subscription.getPlan());
            if (limit != Long.MAX_VALUE && limit > 0) {
                usagePercent = (int) ((subscription.getErrorCount() * 100L) / limit);
            }
        }

        return new Output(projects, errors, subscription, usagePercent);
    }
}
```

- [ ] **Step 5: Criar `GetErrorDetailUseCase`**

```java
// src/main/java/io/errly/backend/application/usecase/dashboard/GetErrorDetailUseCase.java
package io.errly.backend.application.usecase.dashboard;

import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.port.ErrorDocumentRepositoryPort;
import org.springframework.stereotype.Component;

@Component
public class GetErrorDetailUseCase {

    private final ErrorDocumentRepositoryPort errorDocumentRepository;

    public GetErrorDetailUseCase(ErrorDocumentRepositoryPort errorDocumentRepository) {
        this.errorDocumentRepository = errorDocumentRepository;
    }

    public record Input(String errorId) {}
    public record Output(ErrorDocument errorDocument) {}

    public Output execute(Input input) {
        ErrorDocument doc = errorDocumentRepository.findById(input.errorId())
                .orElseThrow(() -> new IllegalArgumentException("Error not found: " + input.errorId()));
        return new Output(doc);
    }
}
```

- [ ] **Step 6: Rodar os testes**

```bash
cd errly-backend && mvn test -pl . -Dtest="GetDashboardUseCaseTest,GetErrorDetailUseCaseTest" -q 2>&1 | tail -20
```
Expected: BUILD SUCCESS, 3 tests passing.

- [ ] **Step 7: Commit**

```bash
git add src/main/java/io/errly/backend/application/usecase/dashboard/
git add src/test/java/io/errly/backend/application/usecase/dashboard/
git commit -m "Add GetDashboardUseCase and GetErrorDetailUseCase with tests"
```

---

## Task 13: Migrar controllers para `controllers/` e `boundaries/`

**Files:**
- Create: `controllers/AuthController.java` (mover de `web/AuthController.java`, injetar use cases)
- Create: `controllers/ProjectController.java` (mover de `web/ProjectController.java`, injetar use cases)
- Create: `controllers/ProjectAlertController.java` (mover de `web/ProjectAlertController.java`, injetar `UpdateAlertSettingsUseCase`)
- Create: `controllers/DashboardController.java` (mover de `web/DashboardController.java`, injetar use cases)
- Create: `boundaries/ErrorIngestionController.java` (mover de `api/ErrorIngestionController.java`, injetar `IngestErrorUseCase`)
- Modify: `test/.../web/DashboardControllerTest.java` → atualizar para mockar use cases
- Modify: `test/.../web/ProjectAlertControllerTest.java` → atualizar para mockar `UpdateAlertSettingsUseCase`

> **Importante:** Os testes `DashboardControllerTest` e `ProjectAlertControllerTest` usam `@WebMvcTest` — após mover os controllers, atualizar o pacote referenciado nos testes.

- [ ] **Step 1: Criar `controllers/AuthController.java`**

Copie `web/AuthController.java` para `controllers/AuthController.java`, alterando:
1. Pacote: `io.errly.backend.controllers`
2. Substituir injeção de `AuthService` por `RegisterUserUseCase`
3. No método `POST /auth/register`, chamar `registerUseCase.execute(new RegisterUserUseCase.Input(email, password))` em vez de `authService.register(email, password)`

- [ ] **Step 2: Criar `controllers/ProjectController.java`**

Copie `web/ProjectController.java` para `controllers/ProjectController.java`, alterando:
1. Pacote: `io.errly.backend.controllers`
2. Substituir `ProjectService.createProject()` por `CreateProjectUseCase.execute()`
3. Substituir `ProjectService.getProjectsForUser()` por `ListUserProjectsUseCase.execute()`
4. Substituir `UserRepository` por `UserRepositoryPort`

- [ ] **Step 3: Criar `controllers/ProjectAlertController.java`**

```java
// src/main/java/io/errly/backend/controllers/ProjectAlertController.java
package io.errly.backend.controllers;

import io.errly.backend.application.usecase.project.UpdateAlertSettingsUseCase;
import io.errly.backend.domain.port.UserRepositoryPort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
public class ProjectAlertController {

    private final UpdateAlertSettingsUseCase updateAlertSettings;
    private final UserRepositoryPort userRepository;

    public ProjectAlertController(UpdateAlertSettingsUseCase updateAlertSettings,
                                  UserRepositoryPort userRepository) {
        this.updateAlertSettings = updateAlertSettings;
        this.userRepository = userRepository;
    }

    public record UpdateAlertSettingsRequest(boolean enabled, List<String> emails) {}

    @PatchMapping("/projects/{id}/alerts")
    public ResponseEntity<Void> updateAlerts(@PathVariable String id,
                                             @RequestBody UpdateAlertSettingsRequest request,
                                             @AuthenticationPrincipal UserDetails userDetails) {
        var user = userRepository.findByEmail(userDetails.getUsername())
                .orElseThrow(() -> new IllegalStateException("User not found"));

        try {
            updateAlertSettings.execute(new UpdateAlertSettingsUseCase.Input(
                    id, user.getId(), request.enabled(), request.emails()
            ));
        } catch (SecurityException e) {
            return ResponseEntity.status(403).build();
        }

        return ResponseEntity.ok().build();
    }
}
```

- [ ] **Step 4: Criar `controllers/DashboardController.java`**

Copie `web/DashboardController.java` para `controllers/DashboardController.java`, alterando:
1. Pacote: `io.errly.backend.controllers`
2. Substituir os 4 repositórios e `ProjectService` direto por injeção de `GetDashboardUseCase` e `GetErrorDetailUseCase`
3. No método `GET /dashboard`: chamar `getDashboard.execute(new GetDashboardUseCase.Input(userId, projectId))`
4. No método `GET /errors/{id}`: chamar `getErrorDetail.execute(new GetErrorDetailUseCase.Input(id))`

- [ ] **Step 5: Criar `boundaries/ErrorIngestionController.java`**

Copie `api/ErrorIngestionController.java` para `boundaries/ErrorIngestionController.java`, alterando:
1. Pacote: `io.errly.backend.boundaries`
2. Substituir `ErrorIngestionService`, `ApiKeyRepository`, `SubscriptionRepository` por `IngestErrorUseCase` e `ApiKeyRepositoryPort`, `SubscriptionRepositoryPort`
3. A lógica de validação de API key permanece no controller (é responsabilidade de boundary), apenas a ingestão é delegada ao use case

- [ ] **Step 6: Atualizar `DashboardControllerTest`**

Atualizar o teste para:
1. Mudar o pacote de import para `io.errly.backend.controllers`
2. Substituir `@WebMvcTest(DashboardController.class)` apontando para o novo `controllers.DashboardController`
3. Trocar os `@MockBean` de repositórios por `@MockBean GetDashboardUseCase` e `@MockBean GetErrorDetailUseCase`
4. Adaptar os métodos de teste para configurar os mocks dos use cases

- [ ] **Step 7: Atualizar `ProjectAlertControllerTest`**

Atualizar o teste para:
1. Mudar o pacote de import para `io.errly.backend.controllers`
2. Substituir `@MockBean ProjectRepository` por `@MockBean UpdateAlertSettingsUseCase`
3. Adaptar os métodos de teste para os novos mocks

- [ ] **Step 8: Rodar todos os testes**

```bash
cd errly-backend && mvn test -q 2>&1 | tail -30
```
Expected: BUILD SUCCESS, todos os testes passando.

- [ ] **Step 9: Commit**

```bash
git add src/main/java/io/errly/backend/controllers/
git add src/main/java/io/errly/backend/boundaries/
git add src/test/java/io/errly/backend/
git commit -m "Migrate controllers and boundaries to use cases"
```

---

## Task 14: Limpeza — remover pacotes antigos

**Files:**
- Delete: `service/` (todos os services originais)
- Delete: `web/` (controllers originais)
- Delete: `api/` (controller original)
- Verify: nenhuma referência aos pacotes antigos permanece

> **Atenção:** Só executar esta task após BUILD SUCCESS na Task 13.

- [ ] **Step 1: Verificar que não há referências aos pacotes antigos**

```bash
cd errly-backend && grep -r "io.errly.backend.service\|io.errly.backend.web\|io.errly.backend.api" src/ --include="*.java" | grep -v "^Binary"
```
Expected: nenhum resultado (ou apenas imports que você vai remover agora).

- [ ] **Step 2: Remover pacotes antigos**

```bash
rm -rf src/main/java/io/errly/backend/service
rm -rf src/main/java/io/errly/backend/web
rm -rf src/main/java/io/errly/backend/api
```

- [ ] **Step 3: Rodar todos os testes para confirmar build verde**

```bash
cd errly-backend && mvn test -q 2>&1 | tail -30
```
Expected: BUILD SUCCESS.

- [ ] **Step 4: Commit**

```bash
git add -A
git commit -m "Remove legacy service, web, and api packages"
```

---

## Task 15: Verificação final

- [ ] **Step 1: Rodar suite completa de testes**

```bash
cd errly-backend && mvn test 2>&1 | tail -50
```
Expected: BUILD SUCCESS, todos os testes passando.

- [ ] **Step 2: Verificar estrutura de pacotes final**

```bash
find errly-backend/src/main/java/io/errly/backend -type d | sort
```
Expected:
```
.../backend
.../backend/application
.../backend/application/usecase
.../backend/application/usecase/alert
.../backend/application/usecase/auth
.../backend/application/usecase/dashboard
.../backend/application/usecase/ingestion
.../backend/application/usecase/project
.../backend/application/usecase/subscription
.../backend/boundaries
.../backend/config
.../backend/controllers
.../backend/domain
.../backend/domain/entity  (ou domain/ se entidades ficaram no raiz)
.../backend/domain/port
.../backend/exception
.../backend/infrastructure
.../backend/infrastructure/alert
.../backend/infrastructure/email
.../backend/infrastructure/llm
.../backend/infrastructure/persistence
.../backend/infrastructure/scheduler
```

- [ ] **Step 3: Commit final**

```bash
git add -A
git commit -m "Complete clean architecture migration to use cases"
```

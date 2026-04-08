# Error Rules — Ignorar e Resolver Erros

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Permitir que o cliente marque erros como "Ignorar" (descarta ocorrências futuras) ou "Resolvido" (descarta até o erro voltar, quando então envia email de alerta e o erro retorna ao dashboard).

**Architecture:** Nova entidade `ErrorRule` no PostgreSQL com unique constraint em `(projectId, exceptionClass, requestUri)`. A ingestão consulta essa tabela antes de salvar. O dashboard filtra erros com regra ativa. Dois novos use cases criam/sobrescrevem regras; um terceiro envia o email de alerta quando um erro "resolvido" volta.

**Tech Stack:** Java 21, Spring Boot, JPA/Hibernate, Thymeleaf, JUnit 5 + Mockito.

---

## Mapa de arquivos

**Criar:**
- `domain/ErrorRuleStatus.java` — enum IGNORED | RESOLVED
- `domain/ErrorRule.java` — entidade JPA
- `domain/port/ErrorRuleRepositoryPort.java` — port de domínio
- `repository/ErrorRuleRepository.java` — Spring Data JPA
- `infrastructure/persistence/JpaErrorRuleRepository.java` — adaptador
- `application/usecase/errorrule/IgnoreErrorUseCase.java`
- `application/usecase/errorrule/ResolveErrorUseCase.java`
- `application/usecase/alert/SendResolvedReturnedAlertUseCase.java`
- `resources/templates/email/resolved-returned.html`
- `test/.../errorrule/IgnoreErrorUseCaseTest.java`
- `test/.../errorrule/ResolveErrorUseCaseTest.java`
- `test/.../alert/SendResolvedReturnedAlertUseCaseTest.java`

**Modificar:**
- `domain/port/EmailNotificationPort.java` — adicionar `sendResolvedReturnedAlert`
- `infrastructure/email/EmailService.java` — implementar `sendResolvedReturnedAlert`
- `application/usecase/ingestion/IngestErrorUseCase.java` — checar regra antes do save
- `test/.../ingestion/IngestErrorUseCaseTest.java` — adicionar mock do novo port + testes da regra
- `application/usecase/dashboard/GetDashboardUseCase.java` — filtrar erros com regra ativa
- `test/.../dashboard/GetDashboardUseCaseTest.java` — adicionar mock + testes de filtro
- `controllers/DashboardController.java` — dois novos endpoints POST
- `resources/templates/dashboard.html` — botões + modal de confirmação

---

## Task 1: ErrorRuleStatus e ErrorRule

**Files:**
- Create: `errly-backend/src/main/java/io/errly/backend/domain/ErrorRuleStatus.java`
- Create: `errly-backend/src/main/java/io/errly/backend/domain/ErrorRule.java`

- [ ] **Step 1: Criar enum ErrorRuleStatus**

```java
// errly-backend/src/main/java/io/errly/backend/domain/ErrorRuleStatus.java
package io.errly.backend.domain;

public enum ErrorRuleStatus {
    IGNORED, RESOLVED
}
```

- [ ] **Step 2: Criar entidade ErrorRule**

```java
// errly-backend/src/main/java/io/errly/backend/domain/ErrorRule.java
package io.errly.backend.domain;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "error_rules", uniqueConstraints = {
    @UniqueConstraint(columnNames = {"project_id", "exception_class", "request_uri"})
})
public class ErrorRule {

    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    @Column(name = "project_id", nullable = false)
    private String projectId;

    @Column(name = "exception_class", nullable = false)
    private String exceptionClass;

    @Column(name = "request_uri", nullable = false)
    private String requestUri;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ErrorRuleStatus status;

    private Instant createdAt = Instant.now();

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getProjectId() { return projectId; }
    public void setProjectId(String projectId) { this.projectId = projectId; }
    public String getExceptionClass() { return exceptionClass; }
    public void setExceptionClass(String exceptionClass) { this.exceptionClass = exceptionClass; }
    public String getRequestUri() { return requestUri; }
    public void setRequestUri(String requestUri) { this.requestUri = requestUri; }
    public ErrorRuleStatus getStatus() { return status; }
    public void setStatus(ErrorRuleStatus status) { this.status = status; }
    public Instant getCreatedAt() { return createdAt; }
}
```

- [ ] **Step 3: Commit**

```bash
cd /home/guibushido/MyProjects/errly/errly-backend
git add src/main/java/io/errly/backend/domain/ErrorRuleStatus.java \
        src/main/java/io/errly/backend/domain/ErrorRule.java
git commit -m "adiciona entidade ErrorRule e enum ErrorRuleStatus"
```

---

## Task 2: Port + Spring Data repository + adaptador JPA

**Files:**
- Create: `errly-backend/src/main/java/io/errly/backend/domain/port/ErrorRuleRepositoryPort.java`
- Create: `errly-backend/src/main/java/io/errly/backend/repository/ErrorRuleRepository.java`
- Create: `errly-backend/src/main/java/io/errly/backend/infrastructure/persistence/JpaErrorRuleRepository.java`

- [ ] **Step 1: Criar ErrorRuleRepositoryPort**

```java
// errly-backend/src/main/java/io/errly/backend/domain/port/ErrorRuleRepositoryPort.java
package io.errly.backend.domain.port;

import io.errly.backend.domain.ErrorRule;
import java.util.List;
import java.util.Optional;

public interface ErrorRuleRepositoryPort {
    Optional<ErrorRule> findBySignature(String projectId, String exceptionClass, String requestUri);
    List<ErrorRule> findAllByProjectId(String projectId);
    ErrorRule save(ErrorRule rule);
    void deleteById(String id);
}
```

- [ ] **Step 2: Criar ErrorRuleRepository (Spring Data)**

```java
// errly-backend/src/main/java/io/errly/backend/repository/ErrorRuleRepository.java
package io.errly.backend.repository;

import io.errly.backend.domain.ErrorRule;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface ErrorRuleRepository extends JpaRepository<ErrorRule, String> {
    Optional<ErrorRule> findByProjectIdAndExceptionClassAndRequestUri(
            String projectId, String exceptionClass, String requestUri);
    List<ErrorRule> findAllByProjectId(String projectId);
}
```

- [ ] **Step 3: Criar JpaErrorRuleRepository (adaptador)**

```java
// errly-backend/src/main/java/io/errly/backend/infrastructure/persistence/JpaErrorRuleRepository.java
package io.errly.backend.infrastructure.persistence;

import io.errly.backend.domain.ErrorRule;
import io.errly.backend.domain.port.ErrorRuleRepositoryPort;
import io.errly.backend.repository.ErrorRuleRepository;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;

@Repository
public class JpaErrorRuleRepository implements ErrorRuleRepositoryPort {

    private final ErrorRuleRepository springRepo;

    public JpaErrorRuleRepository(ErrorRuleRepository springRepo) {
        this.springRepo = springRepo;
    }

    @Override
    public Optional<ErrorRule> findBySignature(String projectId, String exceptionClass, String requestUri) {
        return springRepo.findByProjectIdAndExceptionClassAndRequestUri(projectId, exceptionClass, requestUri);
    }

    @Override
    public List<ErrorRule> findAllByProjectId(String projectId) {
        return springRepo.findAllByProjectId(projectId);
    }

    @Override
    public ErrorRule save(ErrorRule rule) {
        return springRepo.save(rule);
    }

    @Override
    public void deleteById(String id) {
        springRepo.deleteById(id);
    }
}
```

- [ ] **Step 4: Commit**

```bash
git add src/main/java/io/errly/backend/domain/port/ErrorRuleRepositoryPort.java \
        src/main/java/io/errly/backend/repository/ErrorRuleRepository.java \
        src/main/java/io/errly/backend/infrastructure/persistence/JpaErrorRuleRepository.java
git commit -m "adiciona ErrorRuleRepositoryPort e adaptador JPA"
```

---

## Task 3: IgnoreErrorUseCase (TDD)

**Files:**
- Create: `errly-backend/src/main/java/io/errly/backend/application/usecase/errorrule/IgnoreErrorUseCase.java`
- Create: `errly-backend/src/test/java/io/errly/backend/application/usecase/errorrule/IgnoreErrorUseCaseTest.java`

- [ ] **Step 1: Criar diretório de testes**

```bash
mkdir -p src/test/java/io/errly/backend/application/usecase/errorrule
```

- [ ] **Step 2: Escrever o teste (falha esperada — a classe não existe ainda)**

```java
// errly-backend/src/test/java/io/errly/backend/application/usecase/errorrule/IgnoreErrorUseCaseTest.java
package io.errly.backend.application.usecase.errorrule;

import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.ErrorRule;
import io.errly.backend.domain.ErrorRuleStatus;
import io.errly.backend.domain.port.ErrorDocumentRepositoryPort;
import io.errly.backend.domain.port.ErrorRuleRepositoryPort;
import io.errly.backend.domain.port.ProjectRepositoryPort;
import io.errly.backend.domain.Project;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

class IgnoreErrorUseCaseTest {

    ErrorDocumentRepositoryPort errorRepo;
    ErrorRuleRepositoryPort errorRuleRepo;
    ProjectRepositoryPort projectRepo;
    IgnoreErrorUseCase useCase;

    @BeforeEach
    void setUp() {
        errorRepo = mock(ErrorDocumentRepositoryPort.class);
        errorRuleRepo = mock(ErrorRuleRepositoryPort.class);
        projectRepo = mock(ProjectRepositoryPort.class);
        useCase = new IgnoreErrorUseCase(errorRepo, errorRuleRepo, projectRepo);
        when(errorRuleRepo.save(any())).thenAnswer(i -> i.getArgument(0));
    }

    private ErrorDocument docWithClass(String projectId, String exceptionClass, String uri) {
        ErrorDocument doc = new ErrorDocument();
        doc.setProjectId(projectId);
        doc.setExceptionClass(exceptionClass);
        if (uri != null) doc.setRequest(Map.of("endpoint", uri));
        return doc;
    }

    private Project projectWithId(String id) {
        Project p = new Project();
        try {
            var f = Project.class.getDeclaredField("id");
            f.setAccessible(true);
            f.set(p, id);
        } catch (Exception e) { throw new RuntimeException(e); }
        return p;
    }

    @Test
    void cria_regra_ignored_para_assinatura_do_erro() {
        ErrorDocument doc = docWithClass("proj1", "java.lang.IllegalArgumentException", "/api/users");
        when(errorRepo.findById("doc1")).thenReturn(Optional.of(doc));
        when(projectRepo.findByUserId("user1")).thenReturn(List.of(projectWithId("proj1")));
        when(errorRuleRepo.findBySignature("proj1", "java.lang.IllegalArgumentException", "/api/users"))
            .thenReturn(Optional.empty());

        useCase.execute(new IgnoreErrorUseCase.Input("doc1", "user1"));

        verify(errorRuleRepo).save(argThat(rule ->
            rule.getProjectId().equals("proj1") &&
            rule.getExceptionClass().equals("java.lang.IllegalArgumentException") &&
            rule.getRequestUri().equals("/api/users") &&
            rule.getStatus() == ErrorRuleStatus.IGNORED
        ));
    }

    @Test
    void atualiza_regra_existente_para_ignored() {
        ErrorDocument doc = docWithClass("proj1", "com.app.MyException", "/api/orders");
        when(errorRepo.findById("doc1")).thenReturn(Optional.of(doc));
        when(projectRepo.findByUserId("user1")).thenReturn(List.of(projectWithId("proj1")));

        ErrorRule existing = new ErrorRule();
        existing.setProjectId("proj1");
        existing.setExceptionClass("com.app.MyException");
        existing.setRequestUri("/api/orders");
        existing.setStatus(ErrorRuleStatus.RESOLVED);

        when(errorRuleRepo.findBySignature("proj1", "com.app.MyException", "/api/orders"))
            .thenReturn(Optional.of(existing));

        useCase.execute(new IgnoreErrorUseCase.Input("doc1", "user1"));

        verify(errorRuleRepo).save(argThat(rule -> rule.getStatus() == ErrorRuleStatus.IGNORED));
    }

    @Test
    void nao_age_quando_documento_nao_encontrado() {
        when(errorRepo.findById("nope")).thenReturn(Optional.empty());
        useCase.execute(new IgnoreErrorUseCase.Input("nope", "user1"));
        verify(errorRuleRepo, never()).save(any());
    }

    @Test
    void nao_age_quando_usuario_nao_e_dono_do_projeto() {
        ErrorDocument doc = docWithClass("proj-outro", "java.lang.Exception", "/api");
        when(errorRepo.findById("doc1")).thenReturn(Optional.of(doc));
        when(projectRepo.findByUserId("user1")).thenReturn(List.of(projectWithId("proj-meu")));

        useCase.execute(new IgnoreErrorUseCase.Input("doc1", "user1"));

        verify(errorRuleRepo, never()).save(any());
    }

    @Test
    void usa_string_vazia_como_uri_quando_request_e_null() {
        ErrorDocument doc = new ErrorDocument();
        doc.setProjectId("proj1");
        doc.setExceptionClass("java.lang.RuntimeException");
        // request is null

        when(errorRepo.findById("doc1")).thenReturn(Optional.of(doc));
        when(projectRepo.findByUserId("user1")).thenReturn(List.of(projectWithId("proj1")));
        when(errorRuleRepo.findBySignature("proj1", "java.lang.RuntimeException", ""))
            .thenReturn(Optional.empty());

        useCase.execute(new IgnoreErrorUseCase.Input("doc1", "user1"));

        verify(errorRuleRepo).save(argThat(rule -> rule.getRequestUri().equals("")));
    }
}
```

- [ ] **Step 3: Rodar o teste para confirmar falha de compilação**

```bash
cd /home/guibushido/MyProjects/errly/errly-backend
mvn test -Dtest=IgnoreErrorUseCaseTest 2>&1 | tail -20
```

Esperado: erro de compilação — `IgnoreErrorUseCase` não existe.

- [ ] **Step 4: Criar IgnoreErrorUseCase**

```java
// errly-backend/src/main/java/io/errly/backend/application/usecase/errorrule/IgnoreErrorUseCase.java
package io.errly.backend.application.usecase.errorrule;

import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.ErrorRule;
import io.errly.backend.domain.ErrorRuleStatus;
import io.errly.backend.domain.port.ErrorDocumentRepositoryPort;
import io.errly.backend.domain.port.ErrorRuleRepositoryPort;
import io.errly.backend.domain.port.ProjectRepositoryPort;
import org.springframework.stereotype.Component;

@Component
public class IgnoreErrorUseCase {

    private final ErrorDocumentRepositoryPort errorRepo;
    private final ErrorRuleRepositoryPort errorRuleRepo;
    private final ProjectRepositoryPort projectRepo;

    public IgnoreErrorUseCase(ErrorDocumentRepositoryPort errorRepo,
                               ErrorRuleRepositoryPort errorRuleRepo,
                               ProjectRepositoryPort projectRepo) {
        this.errorRepo = errorRepo;
        this.errorRuleRepo = errorRuleRepo;
        this.projectRepo = projectRepo;
    }

    public record Input(String errorDocumentId, String userId) {}
    public record Output() {}

    public Output execute(Input input) {
        ErrorDocument doc = errorRepo.findById(input.errorDocumentId()).orElse(null);
        if (doc == null) return new Output();

        boolean ownsProject = projectRepo.findByUserId(input.userId())
                .stream().anyMatch(p -> p.getId().equals(doc.getProjectId()));
        if (!ownsProject) return new Output();

        String uri = doc.getRequest() != null && doc.getRequest().get("endpoint") != null
                ? (String) doc.getRequest().get("endpoint") : "";

        ErrorRule rule = errorRuleRepo
                .findBySignature(doc.getProjectId(), doc.getExceptionClass(), uri)
                .orElseGet(ErrorRule::new);
        rule.setProjectId(doc.getProjectId());
        rule.setExceptionClass(doc.getExceptionClass());
        rule.setRequestUri(uri);
        rule.setStatus(ErrorRuleStatus.IGNORED);
        errorRuleRepo.save(rule);
        return new Output();
    }
}
```

- [ ] **Step 5: Rodar o teste para confirmar que passa**

```bash
mvn test -Dtest=IgnoreErrorUseCaseTest 2>&1 | tail -15
```

Esperado: `BUILD SUCCESS`, todos os testes passando.

- [ ] **Step 6: Commit**

```bash
git add src/main/java/io/errly/backend/application/usecase/errorrule/IgnoreErrorUseCase.java \
        src/test/java/io/errly/backend/application/usecase/errorrule/IgnoreErrorUseCaseTest.java
git commit -m "implementa IgnoreErrorUseCase com testes"
```

---

## Task 4: ResolveErrorUseCase (TDD)

**Files:**
- Create: `errly-backend/src/main/java/io/errly/backend/application/usecase/errorrule/ResolveErrorUseCase.java`
- Create: `errly-backend/src/test/java/io/errly/backend/application/usecase/errorrule/ResolveErrorUseCaseTest.java`

- [ ] **Step 1: Escrever o teste**

```java
// errly-backend/src/test/java/io/errly/backend/application/usecase/errorrule/ResolveErrorUseCaseTest.java
package io.errly.backend.application.usecase.errorrule;

import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.ErrorRule;
import io.errly.backend.domain.ErrorRuleStatus;
import io.errly.backend.domain.Project;
import io.errly.backend.domain.port.ErrorDocumentRepositoryPort;
import io.errly.backend.domain.port.ErrorRuleRepositoryPort;
import io.errly.backend.domain.port.ProjectRepositoryPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

class ResolveErrorUseCaseTest {

    ErrorDocumentRepositoryPort errorRepo;
    ErrorRuleRepositoryPort errorRuleRepo;
    ProjectRepositoryPort projectRepo;
    ResolveErrorUseCase useCase;

    @BeforeEach
    void setUp() {
        errorRepo = mock(ErrorDocumentRepositoryPort.class);
        errorRuleRepo = mock(ErrorRuleRepositoryPort.class);
        projectRepo = mock(ProjectRepositoryPort.class);
        useCase = new ResolveErrorUseCase(errorRepo, errorRuleRepo, projectRepo);
        when(errorRuleRepo.save(any())).thenAnswer(i -> i.getArgument(0));
    }

    private Project projectWithId(String id) {
        Project p = new Project();
        try {
            var f = Project.class.getDeclaredField("id");
            f.setAccessible(true);
            f.set(p, id);
        } catch (Exception e) { throw new RuntimeException(e); }
        return p;
    }

    @Test
    void cria_regra_resolved_para_assinatura_do_erro() {
        ErrorDocument doc = new ErrorDocument();
        doc.setProjectId("proj1");
        doc.setExceptionClass("com.app.PaymentException");
        doc.setRequest(Map.of("endpoint", "/api/payments"));

        when(errorRepo.findById("doc1")).thenReturn(Optional.of(doc));
        when(projectRepo.findByUserId("user1")).thenReturn(List.of(projectWithId("proj1")));
        when(errorRuleRepo.findBySignature("proj1", "com.app.PaymentException", "/api/payments"))
            .thenReturn(Optional.empty());

        useCase.execute(new ResolveErrorUseCase.Input("doc1", "user1"));

        verify(errorRuleRepo).save(argThat(rule ->
            rule.getProjectId().equals("proj1") &&
            rule.getExceptionClass().equals("com.app.PaymentException") &&
            rule.getRequestUri().equals("/api/payments") &&
            rule.getStatus() == ErrorRuleStatus.RESOLVED
        ));
    }

    @Test
    void nao_age_quando_usuario_nao_e_dono_do_projeto() {
        ErrorDocument doc = new ErrorDocument();
        doc.setProjectId("proj-outro");
        doc.setExceptionClass("java.lang.Exception");

        when(errorRepo.findById("doc1")).thenReturn(Optional.of(doc));
        when(projectRepo.findByUserId("user1")).thenReturn(List.of(projectWithId("proj-meu")));

        useCase.execute(new ResolveErrorUseCase.Input("doc1", "user1"));

        verify(errorRuleRepo, never()).save(any());
    }

    @Test
    void nao_age_quando_documento_nao_encontrado() {
        when(errorRepo.findById("nope")).thenReturn(Optional.empty());
        useCase.execute(new ResolveErrorUseCase.Input("nope", "user1"));
        verify(errorRuleRepo, never()).save(any());
    }
}
```

- [ ] **Step 2: Rodar o teste para confirmar falha de compilação**

```bash
mvn test -Dtest=ResolveErrorUseCaseTest 2>&1 | tail -10
```

Esperado: erro de compilação — `ResolveErrorUseCase` não existe.

- [ ] **Step 3: Criar ResolveErrorUseCase**

```java
// errly-backend/src/main/java/io/errly/backend/application/usecase/errorrule/ResolveErrorUseCase.java
package io.errly.backend.application.usecase.errorrule;

import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.ErrorRule;
import io.errly.backend.domain.ErrorRuleStatus;
import io.errly.backend.domain.port.ErrorDocumentRepositoryPort;
import io.errly.backend.domain.port.ErrorRuleRepositoryPort;
import io.errly.backend.domain.port.ProjectRepositoryPort;
import org.springframework.stereotype.Component;

@Component
public class ResolveErrorUseCase {

    private final ErrorDocumentRepositoryPort errorRepo;
    private final ErrorRuleRepositoryPort errorRuleRepo;
    private final ProjectRepositoryPort projectRepo;

    public ResolveErrorUseCase(ErrorDocumentRepositoryPort errorRepo,
                                ErrorRuleRepositoryPort errorRuleRepo,
                                ProjectRepositoryPort projectRepo) {
        this.errorRepo = errorRepo;
        this.errorRuleRepo = errorRuleRepo;
        this.projectRepo = projectRepo;
    }

    public record Input(String errorDocumentId, String userId) {}
    public record Output() {}

    public Output execute(Input input) {
        ErrorDocument doc = errorRepo.findById(input.errorDocumentId()).orElse(null);
        if (doc == null) return new Output();

        boolean ownsProject = projectRepo.findByUserId(input.userId())
                .stream().anyMatch(p -> p.getId().equals(doc.getProjectId()));
        if (!ownsProject) return new Output();

        String uri = doc.getRequest() != null && doc.getRequest().get("endpoint") != null
                ? (String) doc.getRequest().get("endpoint") : "";

        ErrorRule rule = errorRuleRepo
                .findBySignature(doc.getProjectId(), doc.getExceptionClass(), uri)
                .orElseGet(ErrorRule::new);
        rule.setProjectId(doc.getProjectId());
        rule.setExceptionClass(doc.getExceptionClass());
        rule.setRequestUri(uri);
        rule.setStatus(ErrorRuleStatus.RESOLVED);
        errorRuleRepo.save(rule);
        return new Output();
    }
}
```

- [ ] **Step 4: Rodar o teste para confirmar que passa**

```bash
mvn test -Dtest=ResolveErrorUseCaseTest 2>&1 | tail -10
```

Esperado: `BUILD SUCCESS`.

- [ ] **Step 5: Commit**

```bash
git add src/main/java/io/errly/backend/application/usecase/errorrule/ResolveErrorUseCase.java \
        src/test/java/io/errly/backend/application/usecase/errorrule/ResolveErrorUseCaseTest.java
git commit -m "implementa ResolveErrorUseCase com testes"
```

---

## Task 5: Email de alerta "erro resolvido voltou"

**Files:**
- Modify: `errly-backend/src/main/java/io/errly/backend/domain/port/EmailNotificationPort.java`
- Modify: `errly-backend/src/main/java/io/errly/backend/infrastructure/email/EmailService.java`
- Create: `errly-backend/src/main/resources/templates/email/resolved-returned.html`
- Create: `errly-backend/src/main/java/io/errly/backend/application/usecase/alert/SendResolvedReturnedAlertUseCase.java`
- Create: `errly-backend/src/test/java/io/errly/backend/application/usecase/alert/SendResolvedReturnedAlertUseCaseTest.java`

- [ ] **Step 1: Adicionar método ao EmailNotificationPort**

No arquivo `errly-backend/src/main/java/io/errly/backend/domain/port/EmailNotificationPort.java`, adicionar a linha após `sendSpikeAlert`:

```java
    void sendResolvedReturnedAlert(Project project, ErrorDocument error);
```

O arquivo completo deve ficar:
```java
package io.errly.backend.domain.port;

import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.Project;
import io.errly.backend.domain.Subscription;

public interface EmailNotificationPort {
    void sendWarningEmail(String recipientEmail, Subscription subscription);
    void sendLimitReachedEmail(String recipientEmail, Subscription subscription);
    void sendNewErrorAlert(Project project, ErrorDocument error);
    void sendSpikeAlert(Project project, ErrorDocument error);
    void sendResolvedReturnedAlert(Project project, ErrorDocument error);
}
```

- [ ] **Step 2: Implementar sendResolvedReturnedAlert em EmailService**

Adicionar o método ao final de `EmailService.java`, antes do método `send` privado:

```java
    @Override
    public void sendResolvedReturnedAlert(Project project, ErrorDocument error) {
        if (project.getAlertEmails().isEmpty()) return;
        try {
            Context ctx = new Context();
            ctx.setVariable("project", project);
            ctx.setVariable("error", error);
            ctx.setVariable("errorUrl", baseUrl + "/errors/" + error.getId());

            String html = templateEngine.process("email/resolved-returned", ctx);
            String subject = "[Errly] Erro resolvido voltou em " + project.getName();

            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setFrom(from);
            helper.setTo(project.getAlertEmails().toArray(new String[0]));
            helper.setSubject(subject);
            helper.setText(html, true);
            mailSender.send(message);
        } catch (MessagingException e) {
            throw new RuntimeException("Failed to send resolved-returned email", e);
        }
    }
```

- [ ] **Step 3: Criar template resolved-returned.html**

```html
<!-- errly-backend/src/main/resources/templates/email/resolved-returned.html -->
<!DOCTYPE html>
<html xmlns:th="http://www.thymeleaf.org">
<head>
    <meta charset="UTF-8">
    <style>
        body { font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", sans-serif; background: #f5f5f5; margin: 0; padding: 20px; }
        .container { max-width: 600px; margin: 0 auto; background: #fff; border-radius: 6px; border: 1px solid #e0e0e0; overflow: hidden; }
        .header { background: #b45309; padding: 20px 24px; }
        .header h1 { color: #fff; margin: 0; font-size: 18px; }
        .badge { display: inline-block; background: rgba(255,255,255,0.2); color: #fff; font-size: 11px; font-weight: 700; padding: 2px 8px; border-radius: 10px; margin-top: 6px; text-transform: uppercase; letter-spacing: 0.5px; }
        .body { padding: 24px; }
        .notice { background: #fffbeb; border: 1px solid #fcd34d; border-radius: 4px; padding: 12px 16px; margin-bottom: 20px; font-size: 13px; color: #92400e; }
        .label { font-size: 11px; color: #999; text-transform: uppercase; letter-spacing: 0.4px; margin-bottom: 4px; }
        .value { font-size: 14px; color: #1a1a1a; margin-bottom: 16px; }
        .location { font-family: monospace; font-size: 13px; background: #f8f8f8; border: 1px solid #ebebeb; border-radius: 4px; padding: 10px 14px; margin-bottom: 16px; }
        .message { font-family: monospace; font-size: 12px; color: #444; background: #fafafa; border-left: 2px solid #e0e0e0; padding: 8px 12px; margin-bottom: 20px; }
        .btn { display: inline-block; background: #b45309; color: #fff; text-decoration: none; padding: 10px 20px; border-radius: 4px; font-size: 14px; font-weight: 600; }
        .footer { padding: 16px 24px; background: #f8f8f8; border-top: 1px solid #e0e0e0; font-size: 12px; color: #999; }
    </style>
</head>
<body>
<div class="container">
    <div class="header">
        <h1 th:text="${project.name}">Project Name</h1>
        <span class="badge">Erro resolvido voltou</span>
    </div>
    <div class="body">
        <div class="notice">
            Um erro que você marcou como <strong>resolvido</strong> voltou a ocorrer na sua aplicação.
        </div>

        <div class="label">Exceção</div>
        <div class="value" th:text="${error.exceptionClass}">com.example.MyException</div>

        <div class="label">Localização</div>
        <div class="location" th:with="
            fqClass=${error.topClass},
            cls=${fqClass != null ? fqClass.substring(fqClass.lastIndexOf('.') + 1) : ''}">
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

        <a th:href="${errorUrl}" class="btn">Ver no dashboard →</a>
    </div>
    <div class="footer">
        Errly · <span th:text="${#temporals.format(#temporals.createNow(), 'yyyy-MM-dd HH:mm')}"></span>
    </div>
</div>
</body>
</html>
```

- [ ] **Step 4: Escrever o teste de SendResolvedReturnedAlertUseCase**

```java
// errly-backend/src/test/java/io/errly/backend/application/usecase/alert/SendResolvedReturnedAlertUseCaseTest.java
package io.errly.backend.application.usecase.alert;

import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.Project;
import io.errly.backend.domain.port.EmailNotificationPort;
import io.errly.backend.domain.port.ProjectRepositoryPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.mockito.Mockito.*;

class SendResolvedReturnedAlertUseCaseTest {

    ProjectRepositoryPort projectRepo;
    EmailNotificationPort emailService;
    SendResolvedReturnedAlertUseCase useCase;

    @BeforeEach
    void setUp() {
        projectRepo = mock(ProjectRepositoryPort.class);
        emailService = mock(EmailNotificationPort.class);
        useCase = new SendResolvedReturnedAlertUseCase(projectRepo, emailService);
    }

    private Project projectWithAlerts(String id, boolean alertsEnabled, List<String> emails) {
        Project p = new Project();
        try {
            var f = Project.class.getDeclaredField("id");
            f.setAccessible(true);
            f.set(p, id);
        } catch (Exception e) { throw new RuntimeException(e); }
        p.setAlertEmailsEnabled(alertsEnabled);
        p.setAlertEmails(emails);
        return p;
    }

    @Test
    void envia_email_quando_projeto_tem_alertas_configurados() {
        Project project = projectWithAlerts("proj1", true, List.of("dev@app.com"));
        ErrorDocument error = new ErrorDocument();

        when(projectRepo.findById("proj1")).thenReturn(Optional.of(project));

        useCase.execute(new SendResolvedReturnedAlertUseCase.Input("proj1", error));

        verify(emailService).sendResolvedReturnedAlert(project, error);
    }

    @Test
    void nao_envia_quando_projeto_nao_encontrado() {
        when(projectRepo.findById("nope")).thenReturn(Optional.empty());
        useCase.execute(new SendResolvedReturnedAlertUseCase.Input("nope", new ErrorDocument()));
        verify(emailService, never()).sendResolvedReturnedAlert(any(), any());
    }

    @Test
    void nao_envia_quando_alertas_desabilitados() {
        Project project = projectWithAlerts("proj1", false, List.of("dev@app.com"));
        when(projectRepo.findById("proj1")).thenReturn(Optional.of(project));

        useCase.execute(new SendResolvedReturnedAlertUseCase.Input("proj1", new ErrorDocument()));

        verify(emailService, never()).sendResolvedReturnedAlert(any(), any());
    }

    @Test
    void nao_envia_quando_lista_de_emails_vazia() {
        Project project = projectWithAlerts("proj1", true, List.of());
        when(projectRepo.findById("proj1")).thenReturn(Optional.of(project));

        useCase.execute(new SendResolvedReturnedAlertUseCase.Input("proj1", new ErrorDocument()));

        verify(emailService, never()).sendResolvedReturnedAlert(any(), any());
    }
}
```

- [ ] **Step 5: Rodar o teste para confirmar falha de compilação**

```bash
mvn test -Dtest=SendResolvedReturnedAlertUseCaseTest 2>&1 | tail -10
```

Esperado: erro de compilação — `SendResolvedReturnedAlertUseCase` não existe.

- [ ] **Step 6: Criar SendResolvedReturnedAlertUseCase**

```java
// errly-backend/src/main/java/io/errly/backend/application/usecase/alert/SendResolvedReturnedAlertUseCase.java
package io.errly.backend.application.usecase.alert;

import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.Project;
import io.errly.backend.domain.port.EmailNotificationPort;
import io.errly.backend.domain.port.ProjectRepositoryPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
public class SendResolvedReturnedAlertUseCase {

    private static final Logger log = LoggerFactory.getLogger(SendResolvedReturnedAlertUseCase.class);

    private final ProjectRepositoryPort projectRepo;
    private final EmailNotificationPort emailService;

    public SendResolvedReturnedAlertUseCase(ProjectRepositoryPort projectRepo,
                                             EmailNotificationPort emailService) {
        this.projectRepo = projectRepo;
        this.emailService = emailService;
    }

    public record Input(String projectId, ErrorDocument error) {}
    public record Output() {}

    public Output execute(Input input) {
        Optional<Project> projectOpt = projectRepo.findById(input.projectId());
        if (projectOpt.isEmpty()) {
            log.debug("ALERT resolved-returned skipped: project not found projectId={}", input.projectId());
            return new Output();
        }

        Project project = projectOpt.get();
        if (!project.isAlertEmailsEnabled() || project.getAlertEmails().isEmpty()) {
            log.debug("ALERT resolved-returned skipped: alerts disabled or no emails projectId={}", input.projectId());
            return new Output();
        }

        log.debug("ALERT resolved-returned sent: projectId={} docId={}", input.projectId(), input.error().getId());
        emailService.sendResolvedReturnedAlert(project, input.error());
        return new Output();
    }
}
```

- [ ] **Step 7: Rodar o teste para confirmar que passa**

```bash
mvn test -Dtest=SendResolvedReturnedAlertUseCaseTest 2>&1 | tail -10
```

Esperado: `BUILD SUCCESS`.

- [ ] **Step 8: Commit**

```bash
git add src/main/java/io/errly/backend/domain/port/EmailNotificationPort.java \
        src/main/java/io/errly/backend/infrastructure/email/EmailService.java \
        src/main/resources/templates/email/resolved-returned.html \
        src/main/java/io/errly/backend/application/usecase/alert/SendResolvedReturnedAlertUseCase.java \
        src/test/java/io/errly/backend/application/usecase/alert/SendResolvedReturnedAlertUseCaseTest.java
git commit -m "adiciona email e use case de alerta para erro resolvido que voltou"
```

---

## Task 6: Modificar IngestErrorUseCase para checar regras (TDD)

**Files:**
- Modify: `errly-backend/src/main/java/io/errly/backend/application/usecase/ingestion/IngestErrorUseCase.java`
- Modify: `errly-backend/src/test/java/io/errly/backend/application/usecase/ingestion/IngestErrorUseCaseTest.java`

- [ ] **Step 1: Adicionar mocks no setUp() do IngestErrorUseCaseTest**

No arquivo `IngestErrorUseCaseTest.java`, adicionar campos e atualizar `setUp()`:

Adicionar campos após `BodyMaskingService bodyMaskingService;`:
```java
    io.errly.backend.domain.port.ErrorRuleRepositoryPort errorRuleRepo;
    io.errly.backend.application.usecase.alert.SendResolvedReturnedAlertUseCase sendResolvedReturnedAlert;
```

Atualizar `setUp()` — adicionar antes do `bodyMaskingService = new BodyMaskingService(...)`:
```java
        errorRuleRepo = mock(io.errly.backend.domain.port.ErrorRuleRepositoryPort.class);
        sendResolvedReturnedAlert = mock(io.errly.backend.application.usecase.alert.SendResolvedReturnedAlertUseCase.class);
        when(errorRuleRepo.findBySignature(any(), any(), any())).thenReturn(java.util.Optional.empty());
        when(sendResolvedReturnedAlert.execute(any())).thenReturn(new io.errly.backend.application.usecase.alert.SendResolvedReturnedAlertUseCase.Output());
```

Atualizar construtor do use case na última linha do `setUp()`:
```java
        useCase = new IngestErrorUseCase(errorRepo, llmService, bodyPort, enforceUseCase,
                sendNewErrorAlert, sendSpikeAlert, taskExecutor, bodyMaskingService,
                errorRuleRepo, sendResolvedReturnedAlert);
```

- [ ] **Step 2: Adicionar testes para as novas regras de ingestão**

Adicionar os métodos abaixo ao final da classe `IngestErrorUseCaseTest`:

```java
    @Test
    void descarta_silenciosamente_quando_regra_IGNORED_existe() {
        var rule = new io.errly.backend.domain.ErrorRule();
        rule.setStatus(io.errly.backend.domain.ErrorRuleStatus.IGNORED);

        when(errorRuleRepo.findBySignature(any(), any(), any()))
            .thenReturn(java.util.Optional.of(rule));

        var output = useCase.execute(new IngestErrorUseCase.Input("proj1", "user1", Plan.FREE, basicPayload()));

        assertThat(output.document()).isNull();
        verify(errorRepo, never()).save(any());
    }

    @Test
    void quando_regra_RESOLVED_deleta_regra_envia_alerta_e_salva_normalmente() {
        var rule = new io.errly.backend.domain.ErrorRule();
        rule.setId("rule-id-1");
        rule.setStatus(io.errly.backend.domain.ErrorRuleStatus.RESOLVED);

        when(errorRuleRepo.findBySignature(any(), any(), any()))
            .thenReturn(java.util.Optional.of(rule));
        when(errorRepo.findByProjectIdAndTopClassAndTopMethodAndTopLine(any(), any(), any(), anyInt()))
            .thenReturn(java.util.Optional.empty());
        when(errorRepo.save(any())).thenAnswer(i -> i.getArgument(0));

        useCase.execute(new IngestErrorUseCase.Input("proj1", "user1", Plan.FREE, basicPayload()));

        verify(errorRuleRepo).deleteById("rule-id-1");
        verify(sendResolvedReturnedAlert).execute(any());
        verify(errorRepo, atLeastOnce()).save(any());
    }
```

- [ ] **Step 3: Rodar os testes para confirmar falha de compilação**

```bash
mvn test -Dtest=IngestErrorUseCaseTest 2>&1 | tail -20
```

Esperado: erro de compilação — o construtor de `IngestErrorUseCase` não aceita os novos parâmetros ainda.

- [ ] **Step 4: Modificar IngestErrorUseCase**

Adicionar os dois novos campos e parâmetros de construtor, e a checagem de regra no início de `execute()`.

No início da classe, adicionar campos após `BodyMaskingService bodyMaskingService;`:
```java
    private final ErrorRuleRepositoryPort errorRuleRepo;
    private final SendResolvedReturnedAlertUseCase sendResolvedReturnedAlert;
```

Adicionar `import` statements necessários no topo do arquivo:
```java
import io.errly.backend.domain.ErrorRule;
import io.errly.backend.domain.ErrorRuleStatus;
import io.errly.backend.domain.port.ErrorRuleRepositoryPort;
import io.errly.backend.application.usecase.alert.SendResolvedReturnedAlertUseCase;
```

Atualizar o construtor para aceitar os dois novos parâmetros ao final:
```java
    public IngestErrorUseCase(ErrorDocumentRepositoryPort errorRepo,
                              LlmServicePort llmService,
                              ErrorDocumentBodyPort bodyPort,
                              EnforceSubscriptionLimitUseCase enforceSubscriptionLimit,
                              SendNewErrorAlertUseCase sendNewErrorAlert,
                              SendSpikeAlertUseCase sendSpikeAlert,
                              @Qualifier("errlyTaskExecutor") TaskExecutor taskExecutor,
                              BodyMaskingService bodyMaskingService,
                              ErrorRuleRepositoryPort errorRuleRepo,
                              SendResolvedReturnedAlertUseCase sendResolvedReturnedAlert) {
        this.errorRepo = errorRepo;
        this.llmService = llmService;
        this.bodyPort = bodyPort;
        this.enforceSubscriptionLimit = enforceSubscriptionLimit;
        this.sendNewErrorAlert = sendNewErrorAlert;
        this.sendSpikeAlert = sendSpikeAlert;
        this.taskExecutor = taskExecutor;
        this.bodyMaskingService = bodyMaskingService;
        this.errorRuleRepo = errorRuleRepo;
        this.sendResolvedReturnedAlert = sendResolvedReturnedAlert;
    }
```

No método `execute()`, adicionar **após** `IngestErrorRequest payload = input.payload();` (a linha já existente) e **antes** de `String topClass = payload.topClass();`:
```java
        String reqUri = payload.request() != null && payload.request().get("endpoint") != null
                ? (String) payload.request().get("endpoint") : "";

        Optional<ErrorRule> ruleOpt = errorRuleRepo.findBySignature(input.projectId(), payload.exceptionClass(), reqUri);
        boolean resolvedReturned = ruleOpt.map(r -> r.getStatus() == ErrorRuleStatus.RESOLVED).orElse(false);
        if (ruleOpt.isPresent()) {
            ErrorRule rule = ruleOpt.get();
            if (rule.getStatus() == ErrorRuleStatus.IGNORED) {
                log.debug("INGEST discarded: IGNORED rule projectId={} class={}", input.projectId(), payload.exceptionClass());
                return new Output(null);
            }
            if (resolvedReturned) {
                log.debug("INGEST resolved error returned: projectId={} class={}", input.projectId(), payload.exceptionClass());
                errorRuleRepo.deleteById(rule.getId());
            }
        }
```

No final do método `execute()`, antes de `return new Output(finalSaved);` (path de novo documento) e antes de `return new Output(doc);` (path de deduplicação), adicionar em ambos os retornos:

Para o caminho de **novo documento** (antes de `return new Output(finalSaved);`):
```java
        if (resolvedReturned) {
            sendResolvedReturnedAlert.execute(new SendResolvedReturnedAlertUseCase.Input(input.projectId(), finalSaved));
        }
        return new Output(finalSaved);
```

Para o caminho de **deduplicação** (antes de `return new Output(doc);`):
```java
        if (resolvedReturned) {
            sendResolvedReturnedAlert.execute(new SendResolvedReturnedAlertUseCase.Input(input.projectId(), doc));
        }
        return new Output(doc);
```

- [ ] **Step 5: Rodar todos os testes de IngestErrorUseCase para confirmar que passam**

```bash
mvn test -Dtest=IngestErrorUseCaseTest 2>&1 | tail -15
```

Esperado: `BUILD SUCCESS`.

- [ ] **Step 6: Commit**

```bash
git add src/main/java/io/errly/backend/application/usecase/ingestion/IngestErrorUseCase.java \
        src/test/java/io/errly/backend/application/usecase/ingestion/IngestErrorUseCaseTest.java
git commit -m "IngestErrorUseCase checa ErrorRule antes de salvar"
```

---

## Task 7: Modificar GetDashboardUseCase para filtrar erros com regra ativa (TDD)

**Files:**
- Modify: `errly-backend/src/main/java/io/errly/backend/application/usecase/dashboard/GetDashboardUseCase.java`
- Modify: `errly-backend/src/test/java/io/errly/backend/application/usecase/dashboard/GetDashboardUseCaseTest.java`

- [ ] **Step 1: Adicionar mock de ErrorRuleRepositoryPort ao setUp() do GetDashboardUseCaseTest**

No arquivo `GetDashboardUseCaseTest.java`, adicionar campo após `ErrorDocumentRepositoryPort errorRepo;`:
```java
    io.errly.backend.domain.port.ErrorRuleRepositoryPort errorRuleRepo;
```

No `setUp()`, adicionar após `errorRepo = mock(ErrorDocumentRepositoryPort.class);`:
```java
        errorRuleRepo = mock(io.errly.backend.domain.port.ErrorRuleRepositoryPort.class);
        when(errorRuleRepo.findAllByProjectId(any())).thenReturn(java.util.List.of());
```

Atualizar construtor do use case:
```java
        useCase = new GetDashboardUseCase(userRepo, subscriptionRepo, projectRepo, errorRepo, errorRuleRepo);
```

- [ ] **Step 2: Adicionar testes de filtro no GetDashboardUseCaseTest**

Adicionar os métodos abaixo ao final da classe:

```java
    @Test
    void filtra_erros_com_regra_IGNORED() {
        User user = userWithId("u1", "user@test.com");
        Project project = projectWithId("proj1");

        when(userRepo.findByEmail("user@test.com")).thenReturn(java.util.Optional.of(user));
        when(subscriptionRepo.findByUserId("u1")).thenReturn(java.util.Optional.empty());
        when(projectRepo.findByUserId("u1")).thenReturn(java.util.List.of(project));

        ErrorDocument hiddenError = new ErrorDocument();
        hiddenError.setExceptionClass("java.lang.IllegalArgumentException");
        hiddenError.setRequest(java.util.Map.of("endpoint", "/api/users"));

        ErrorDocument visibleError = new ErrorDocument();
        visibleError.setExceptionClass("java.lang.NullPointerException");
        visibleError.setRequest(java.util.Map.of("endpoint", "/api/orders"));

        when(errorRepo.findByProjectIdOrderByLastSeenAtDesc("proj1"))
            .thenReturn(java.util.List.of(hiddenError, visibleError));

        io.errly.backend.domain.ErrorRule rule = new io.errly.backend.domain.ErrorRule();
        rule.setExceptionClass("java.lang.IllegalArgumentException");
        rule.setRequestUri("/api/users");
        rule.setStatus(io.errly.backend.domain.ErrorRuleStatus.IGNORED);

        when(errorRuleRepo.findAllByProjectId("proj1")).thenReturn(java.util.List.of(rule));

        var output = useCase.execute(new GetDashboardUseCase.Input("user@test.com", "proj1"));

        assertThat(output.errors()).hasSize(1);
        assertThat(output.errors().get(0).getExceptionClass()).isEqualTo("java.lang.NullPointerException");
    }

    @Test
    void filtra_erros_com_regra_RESOLVED() {
        User user = userWithId("u1", "user@test.com");
        Project project = projectWithId("proj1");

        when(userRepo.findByEmail("user@test.com")).thenReturn(java.util.Optional.of(user));
        when(subscriptionRepo.findByUserId("u1")).thenReturn(java.util.Optional.empty());
        when(projectRepo.findByUserId("u1")).thenReturn(java.util.List.of(project));

        ErrorDocument resolvedError = new ErrorDocument();
        resolvedError.setExceptionClass("com.app.PaymentException");
        resolvedError.setRequest(java.util.Map.of("endpoint", "/api/payments"));

        when(errorRepo.findByProjectIdOrderByLastSeenAtDesc("proj1"))
            .thenReturn(java.util.List.of(resolvedError));

        io.errly.backend.domain.ErrorRule rule = new io.errly.backend.domain.ErrorRule();
        rule.setExceptionClass("com.app.PaymentException");
        rule.setRequestUri("/api/payments");
        rule.setStatus(io.errly.backend.domain.ErrorRuleStatus.RESOLVED);

        when(errorRuleRepo.findAllByProjectId("proj1")).thenReturn(java.util.List.of(rule));

        var output = useCase.execute(new GetDashboardUseCase.Input("user@test.com", "proj1"));

        assertThat(output.errors()).isEmpty();
    }
```

Note: `userWithId` e `projectWithId` já existem no arquivo de teste.

- [ ] **Step 3: Rodar os testes para confirmar falha de compilação**

```bash
mvn test -Dtest=GetDashboardUseCaseTest 2>&1 | tail -15
```

Esperado: erro de compilação — construtor de `GetDashboardUseCase` não aceita 5 parâmetros.

- [ ] **Step 4: Modificar GetDashboardUseCase**

Adicionar campo e parâmetro de construtor:

```java
// Adicionar import no topo
import io.errly.backend.domain.ErrorRule;
import io.errly.backend.domain.port.ErrorRuleRepositoryPort;
import java.util.Set;
import java.util.stream.Collectors;
```

Adicionar campo após `private final ErrorDocumentRepositoryPort errorRepo;`:
```java
    private final ErrorRuleRepositoryPort errorRuleRepo;
```

Atualizar construtor:
```java
    public GetDashboardUseCase(UserRepositoryPort userRepo,
                               SubscriptionRepositoryPort subscriptionRepo,
                               ProjectRepositoryPort projectRepo,
                               ErrorDocumentRepositoryPort errorRepo,
                               ErrorRuleRepositoryPort errorRuleRepo) {
        this.userRepo = userRepo;
        this.subscriptionRepo = subscriptionRepo;
        this.projectRepo = projectRepo;
        this.errorRepo = errorRepo;
        this.errorRuleRepo = errorRuleRepo;
    }
```

No método `execute()`, substituir o bloco `if (activeProjectId != null) { ... }`:

```java
        if (activeProjectId != null) {
            List<ErrorDocument> all = errorRepo.findByProjectIdOrderByLastSeenAtDesc(activeProjectId);
            List<ErrorRule> rules = errorRuleRepo.findAllByProjectId(activeProjectId);
            if (rules.isEmpty()) {
                errors = all;
            } else {
                Set<String> filteredSigs = rules.stream()
                    .map(r -> r.getExceptionClass() + "|" + r.getRequestUri())
                    .collect(Collectors.toSet());
                errors = all.stream()
                    .filter(e -> {
                        String uri = e.getRequest() != null && e.getRequest().get("endpoint") != null
                            ? (String) e.getRequest().get("endpoint") : "";
                        return !filteredSigs.contains(e.getExceptionClass() + "|" + uri);
                    })
                    .toList();
            }
            selectedProjectId = activeProjectId;
        }
```

- [ ] **Step 5: Rodar todos os testes de GetDashboardUseCase para confirmar que passam**

```bash
mvn test -Dtest=GetDashboardUseCaseTest 2>&1 | tail -15
```

Esperado: `BUILD SUCCESS`.

- [ ] **Step 6: Commit**

```bash
git add src/main/java/io/errly/backend/application/usecase/dashboard/GetDashboardUseCase.java \
        src/test/java/io/errly/backend/application/usecase/dashboard/GetDashboardUseCaseTest.java
git commit -m "GetDashboardUseCase filtra erros com ErrorRule ativa"
```

---

## Task 8: Endpoints no DashboardController

**Files:**
- Modify: `errly-backend/src/main/java/io/errly/backend/controllers/DashboardController.java`

- [ ] **Step 1: Adicionar dependências e endpoints ao DashboardController**

O arquivo completo do `DashboardController.java` após a modificação:

```java
package io.errly.backend.controllers;

import io.errly.backend.application.usecase.dashboard.GetDashboardUseCase;
import io.errly.backend.application.usecase.dashboard.GetErrorDetailUseCase;
import io.errly.backend.application.usecase.errorrule.IgnoreErrorUseCase;
import io.errly.backend.application.usecase.errorrule.ResolveErrorUseCase;
import io.errly.backend.domain.port.UserRepositoryPort;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
public class DashboardController {

    private final GetDashboardUseCase getDashboardUseCase;
    private final GetErrorDetailUseCase getErrorDetailUseCase;
    private final UserRepositoryPort userRepo;
    private final IgnoreErrorUseCase ignoreErrorUseCase;
    private final ResolveErrorUseCase resolveErrorUseCase;

    public DashboardController(GetDashboardUseCase getDashboardUseCase,
                               GetErrorDetailUseCase getErrorDetailUseCase,
                               UserRepositoryPort userRepo,
                               IgnoreErrorUseCase ignoreErrorUseCase,
                               ResolveErrorUseCase resolveErrorUseCase) {
        this.getDashboardUseCase = getDashboardUseCase;
        this.getErrorDetailUseCase = getErrorDetailUseCase;
        this.userRepo = userRepo;
        this.ignoreErrorUseCase = ignoreErrorUseCase;
        this.resolveErrorUseCase = resolveErrorUseCase;
    }

    @GetMapping("/dashboard")
    public String dashboard(@AuthenticationPrincipal UserDetails userDetails, Model model,
                            @RequestParam(required = false) String projectId) {
        var output = getDashboardUseCase.execute(new GetDashboardUseCase.Input(userDetails.getUsername(), projectId));
        model.addAttribute("subscription", output.subscription());
        model.addAttribute("usagePercent", output.usagePercent());
        model.addAttribute("planLimit", output.planLimit());
        model.addAttribute("projects", output.projects());
        model.addAttribute("errors", output.errors());
        model.addAttribute("selectedProjectId", output.selectedProjectId());
        return "dashboard";
    }

    @GetMapping("/errors/{id}")
    public String errorDetail(@PathVariable String id,
                              @AuthenticationPrincipal UserDetails userDetails,
                              Model model) {
        String userId = userRepo.findByEmail(userDetails.getUsername()).orElseThrow().getId();
        var output = getErrorDetailUseCase.execute(new GetErrorDetailUseCase.Input(id, userId));
        if (output.error() == null) return "redirect:/dashboard";
        model.addAttribute("error", output.error());
        return "error-detail";
    }

    @PostMapping("/errors/{id}/ignore")
    public String ignoreError(@PathVariable String id,
                              @AuthenticationPrincipal UserDetails userDetails) {
        String userId = userRepo.findByEmail(userDetails.getUsername()).orElseThrow().getId();
        ignoreErrorUseCase.execute(new IgnoreErrorUseCase.Input(id, userId));
        return "redirect:/dashboard";
    }

    @PostMapping("/errors/{id}/resolve")
    public String resolveError(@PathVariable String id,
                               @AuthenticationPrincipal UserDetails userDetails) {
        String userId = userRepo.findByEmail(userDetails.getUsername()).orElseThrow().getId();
        resolveErrorUseCase.execute(new ResolveErrorUseCase.Input(id, userId));
        return "redirect:/dashboard";
    }
}
```

- [ ] **Step 2: Rodar todos os testes para confirmar que nada quebrou**

```bash
mvn test 2>&1 | tail -20
```

Esperado: `BUILD SUCCESS`.

- [ ] **Step 3: Commit**

```bash
git add src/main/java/io/errly/backend/controllers/DashboardController.java
git commit -m "adiciona endpoints POST ignore e resolve no DashboardController"
```

---

## Task 9: UI — botões e modal de confirmação no dashboard

**Files:**
- Modify: `errly-backend/src/main/resources/templates/dashboard.html`

- [ ] **Step 1: Adicionar estilos para os botões e o modal**

No bloco `<style>` do `dashboard.html`, adicionar ao final (antes do fechamento `</style>`):

```css
        /* ── RULE BUTTONS ── */
        .rule-actions {
            display: flex;
            gap: 6px;
            margin-top: 10px;
        }

        .btn-rule {
            font-size: 11px;
            font-family: var(--font-mono);
            font-weight: 500;
            padding: 4px 10px;
            border-radius: 5px;
            border: 1px solid var(--border);
            background: transparent;
            color: var(--text-muted);
            cursor: pointer;
            transition: background 0.15s, color 0.15s, border-color 0.15s;
        }

        .btn-rule:hover { background: rgba(255,255,255,0.05); color: var(--text); border-color: var(--border-hover); }
        .btn-rule.ignore:hover { border-color: rgba(245,158,11,0.4); color: #fcd34d; }
        .btn-rule.resolve:hover { border-color: rgba(52,211,153,0.4); color: var(--green); }

        /* ── MODAL ── */
        .modal-overlay {
            display: none;
            position: fixed;
            inset: 0;
            background: rgba(0,0,0,0.7);
            z-index: 200;
            align-items: center;
            justify-content: center;
        }
        .modal-overlay.open { display: flex; }

        .modal {
            background: var(--surface-2);
            border: 1px solid var(--border-hover);
            border-radius: 10px;
            padding: 24px;
            max-width: 420px;
            width: 90%;
        }

        .modal h3 { font-size: 15px; font-weight: 600; margin-bottom: 8px; color: var(--text); }
        .modal p { font-size: 13px; color: var(--text-muted); margin-bottom: 20px; line-height: 1.6; }

        .modal-actions { display: flex; gap: 10px; justify-content: flex-end; }

        .btn-cancel {
            font-size: 13px; padding: 7px 16px; border-radius: 6px;
            border: 1px solid var(--border); background: transparent;
            color: var(--text-muted); cursor: pointer;
            transition: background 0.15s, color 0.15s;
        }
        .btn-cancel:hover { background: rgba(255,255,255,0.05); color: var(--text); }

        .btn-confirm {
            font-size: 13px; font-weight: 600; padding: 7px 16px; border-radius: 6px;
            border: none; cursor: pointer; transition: opacity 0.15s;
        }
        .btn-confirm:hover { opacity: 0.85; }
        .btn-confirm.ignore { background: #b45309; color: #fff; }
        .btn-confirm.resolve { background: #065f46; color: #fff; }
```

- [ ] **Step 2: Adicionar botões em cada error-card**

No template, dentro do `.error-body`, adicionar após o fechamento do bloco `bodies-section` (logo antes do fechamento `</div>` do `error-body`):

```html
                    <!-- Rule actions -->
                    <div class="rule-actions">
                        <button class="btn-rule ignore"
                                th:onclick="'openModal(\'ignore\', \'' + ${#strings.escapeJavaScript(error.id)} + '\')'">
                            Ignorar
                        </button>
                        <button class="btn-rule resolve"
                                th:onclick="'openModal(\'resolve\', \'' + ${#strings.escapeJavaScript(error.id)} + '\')'">
                            Resolvido
                        </button>
                    </div>
```

- [ ] **Step 3: Adicionar o modal e os formulários ocultos**

Adicionar antes do fechamento `</main>`:

```html
        <!-- Hidden forms for rule actions -->
        <div th:each="error : ${errors}">
            <form th:id="'form-ignore-' + ${error.id}"
                  th:action="@{/errors/{id}/ignore(id=${error.id})}"
                  method="post" style="display:none;">
                <input type="hidden" th:name="${_csrf.parameterName}" th:value="${_csrf.token}"/>
            </form>
            <form th:id="'form-resolve-' + ${error.id}"
                  th:action="@{/errors/{id}/resolve(id=${error.id})}"
                  method="post" style="display:none;">
                <input type="hidden" th:name="${_csrf.parameterName}" th:value="${_csrf.token}"/>
            </form>
        </div>

        <!-- Confirmation modal -->
        <div class="modal-overlay" id="rule-modal">
            <div class="modal">
                <h3 id="modal-title">Confirmar ação</h3>
                <p id="modal-desc"></p>
                <div class="modal-actions">
                    <button class="btn-cancel" onclick="closeModal()">Cancelar</button>
                    <button class="btn-confirm" id="modal-confirm" onclick="confirmModal()">Confirmar</button>
                </div>
            </div>
        </div>
```

- [ ] **Step 4: Adicionar JavaScript para o modal**

No bloco `<script>`, adicionar as funções abaixo antes do fechamento `</script>`:

```javascript
        var _modalAction = null;
        var _modalErrorId = null;

        function openModal(action, errorId) {
            _modalAction = action;
            _modalErrorId = errorId;
            var title = document.getElementById('modal-title');
            var desc  = document.getElementById('modal-desc');
            var btn   = document.getElementById('modal-confirm');
            if (action === 'ignore') {
                title.textContent = 'Ignorar este erro?';
                desc.textContent  = 'Este erro e todas as futuras ocorrências com a mesma assinatura não aparecerão mais no dashboard.';
                btn.className = 'btn-confirm ignore';
                btn.textContent = 'Sim, ignorar';
            } else {
                title.textContent = 'Marcar como resolvido?';
                desc.textContent  = 'Este erro sumirá do dashboard. Se ele voltar a ocorrer, você receberá um email de alerta.';
                btn.className = 'btn-confirm resolve';
                btn.textContent = 'Sim, resolvido';
            }
            document.getElementById('rule-modal').classList.add('open');
        }

        function closeModal() {
            document.getElementById('rule-modal').classList.remove('open');
            _modalAction = null;
            _modalErrorId = null;
        }

        function confirmModal() {
            if (!_modalAction || !_modalErrorId) return;
            var formId = 'form-' + _modalAction + '-' + _modalErrorId;
            var form = document.getElementById(formId);
            if (form) form.submit();
        }

        document.getElementById('rule-modal').addEventListener('click', function(e) {
            if (e.target === this) closeModal();
        });
```

- [ ] **Step 5: Rodar todos os testes para confirmar que nada quebrou**

```bash
mvn test 2>&1 | tail -20
```

Esperado: `BUILD SUCCESS`.

- [ ] **Step 6: Commit**

```bash
git add src/main/resources/templates/dashboard.html
git commit -m "adiciona botoes ignorar e resolvido com modal de confirmacao no dashboard"
```

---

## Task 10: Verificação final

- [ ] **Step 1: Rodar toda a suite de testes**

```bash
cd /home/guibushido/MyProjects/errly/errly-backend && mvn test 2>&1 | tail -30
```

Esperado: `BUILD SUCCESS`, todos os testes passando.

- [ ] **Step 2: Verificar que todos os arquivos novos estão commitados**

```bash
git status
```

Esperado: `nothing to commit, working tree clean`.

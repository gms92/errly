# Security Fixes Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Corrigir as 16 vulnerabilidades de segurança identificadas na auditoria de 2026-03-31, organizadas por superfície de ataque em ordem de severidade decrescente.

**Architecture:** As correções seguem a arquitetura existente — use cases para lógica de domínio, boundaries/controllers para validação de entrada, SecurityConfig para configuração de segurança. Nenhuma nova camada é introduzida.

**Tech Stack:** Java 17, Spring Boot 3.2, Spring Security 6, Thymeleaf, PostgreSQL (JPA), MongoDB, Testcontainers, JUnit 5, Mockito, AssertJ. Rate limiting: `bucket4j-spring-boot-starter` (a adicionar no pom.xml).

---

## Arquivos modificados/criados

| Arquivo | Ação | Motivo |
|---|---|---|
| `pom.xml` | Modificar | Adicionar dependência bucket4j |
| `config/SecurityConfig.java` | Modificar | Reabilitar CSRF, headers de segurança, session cookie |
| `application.yml` | Modificar | Variáveis de ambiente, ddl-auto, session cookie flags |
| `application-dev.yml` | Criar | Valores locais de desenvolvimento |
| `boundaries/ErrorIngestionBoundary.java` | Modificar | Substituir Map por DTO, rate limiting, remover log |
| `boundaries/IngestErrorRequest.java` | Criar | DTO com validação para ingestão |
| `application/usecase/ingestion/IngestErrorUseCase.java` | Modificar | Truncar bodies, validação de campos |
| `application/usecase/auth/RegisterUserUseCase.java` | Modificar | Validação de email e senha |
| `application/usecase/dashboard/GetErrorDetailUseCase.java` | Modificar | Ownership check por userId |
| `application/usecase/dashboard/GetDashboardUseCase.java` | Modificar | Ownership check de projectId |
| `controllers/DashboardController.java` | Modificar | Passar userId para GetErrorDetailUseCase |
| `boundaries/ProjectAlertBoundary.java` | Modificar | Retornar 404 para ambos os erros |
| `src/test/...GetErrorDetailUseCaseTest.java` | Modificar | Testes para ownership check |
| `src/test/...GetDashboardUseCaseTest.java` | Modificar | Testes para ownership check de projectId |
| `src/test/...RegisterUserUseCaseTest.java` | Modificar | Testes para validação de email/senha |
| `src/test/...IngestErrorUseCaseTest.java` | Modificar | Testes para truncamento de bodies |
| `src/test/...ErrorIngestionBoundaryIT.java` | Criar | Testes de integração para rate limiting e validação |

---

## Task 1: Variáveis de ambiente para credenciais (VUL-13)

**Files:**
- Modify: `errly-backend/src/main/resources/application.yml`
- Create: `errly-backend/src/main/resources/application-dev.yml`

> **AÇÃO MANUAL ANTES DE COMEÇAR:** Revogar o app password do Gmail `rgpi pktx mcls rvik` no painel da conta Google e gerar um novo. Não commitar o novo valor — ele vai em variável de ambiente.

- [ ] **Step 1: Substituir credenciais hardcoded por variáveis de ambiente em `application.yml`**

Substituir o conteúdo completo de `application.yml` por:

```yaml
spring:
  datasource:
    url: ${DB_URL:jdbc:postgresql://localhost:5433/errly}
    username: ${DB_USERNAME:errly}
    password: ${DB_PASSWORD:errly}
  jpa:
    hibernate:
      ddl-auto: ${JPA_DDL_AUTO:validate}
    show-sql: false
  data:
    mongodb:
      uri: ${MONGO_URI:mongodb://localhost:27017/errly}
  mail:
    host: ${MAIL_HOST:smtp.gmail.com}
    port: ${MAIL_PORT:587}
    username: ${MAIL_USERNAME:errly.alerts@gmail.com}
    password: ${MAIL_PASSWORD}
    properties:
      mail.smtp.auth: true
      mail.smtp.starttls.enable: true
  servlet:
    session:
      cookie:
        http-only: true
        secure: ${SESSION_COOKIE_SECURE:false}
        same-site: strict

app:
  base-url: ${APP_BASE_URL:http://localhost:8080}

server:
  port: 8080
```

- [ ] **Step 2: Criar `application-dev.yml` com valores locais**

```yaml
spring:
  jpa:
    hibernate:
      ddl-auto: update
  servlet:
    session:
      cookie:
        secure: false

app:
  base-url: http://localhost:8080
```

- [ ] **Step 3: Verificar que a aplicação sobe localmente com o perfil dev**

```bash
cd errly-backend
MAIL_PASSWORD=dummy ./mvnw spring-boot:run -Dspring-boot.run.profiles=dev -Dspring-boot.run.arguments="--spring.mail.host=localhost" 2>&1 | head -30
```

Esperado: aplicação sobe sem `IllegalArgumentException` de propriedade faltante.

- [ ] **Step 4: Commit**

```bash
git add errly-backend/src/main/resources/application.yml errly-backend/src/main/resources/application-dev.yml
git commit -m "Replace hardcoded credentials with environment variables"
```

---

## Task 2: IDOR em `/errors/{id}` — ownership check (VUL-09)

**Files:**
- Modify: `errly-backend/src/main/java/io/errly/backend/application/usecase/dashboard/GetErrorDetailUseCase.java`
- Modify: `errly-backend/src/main/java/io/errly/backend/controllers/DashboardController.java`
- Modify: `errly-backend/src/test/java/io/errly/backend/application/usecase/dashboard/GetErrorDetailUseCaseTest.java`

- [ ] **Step 1: Escrever testes falhando para ownership check**

Substituir o conteúdo de `GetErrorDetailUseCaseTest.java`:

```java
package io.errly.backend.application.usecase.dashboard;

import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.Project;
import io.errly.backend.domain.User;
import io.errly.backend.domain.port.ErrorDocumentRepositoryPort;
import io.errly.backend.domain.port.ProjectRepositoryPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GetErrorDetailUseCaseTest {

    ErrorDocumentRepositoryPort errorRepo;
    ProjectRepositoryPort projectRepo;
    GetErrorDetailUseCase useCase;

    @BeforeEach
    void setUp() {
        errorRepo = mock(ErrorDocumentRepositoryPort.class);
        projectRepo = mock(ProjectRepositoryPort.class);
        useCase = new GetErrorDetailUseCase(errorRepo, projectRepo);
    }

    @Test
    void returnsErrorWhenUserOwnsProject() {
        User user = new User(); user.setId("user-1");
        Project project = new Project(); project.setId("proj-1"); project.setUser(user);

        ErrorDocument doc = new ErrorDocument();
        doc.setProjectId("proj-1");

        when(errorRepo.findById("err-1")).thenReturn(Optional.of(doc));
        when(projectRepo.findByUserId("user-1")).thenReturn(List.of(project));

        GetErrorDetailUseCase.Output output = useCase.execute(new GetErrorDetailUseCase.Input("err-1", "user-1"));

        assertThat(output.error()).isEqualTo(doc);
    }

    @Test
    void returnsNullWhenUserDoesNotOwnProject() {
        User otherUser = new User(); otherUser.setId("user-2");
        Project project = new Project(); project.setId("proj-other"); project.setUser(otherUser);

        ErrorDocument doc = new ErrorDocument();
        doc.setProjectId("proj-other");

        when(errorRepo.findById("err-1")).thenReturn(Optional.of(doc));
        when(projectRepo.findByUserId("user-1")).thenReturn(List.of());

        GetErrorDetailUseCase.Output output = useCase.execute(new GetErrorDetailUseCase.Input("err-1", "user-1"));

        assertThat(output.error()).isNull();
    }

    @Test
    void returnsNullWhenErrorNotFound() {
        when(errorRepo.findById("err-999")).thenReturn(Optional.empty());
        when(projectRepo.findByUserId("user-1")).thenReturn(List.of());

        GetErrorDetailUseCase.Output output = useCase.execute(new GetErrorDetailUseCase.Input("err-999", "user-1"));

        assertThat(output.error()).isNull();
    }
}
```

- [ ] **Step 2: Rodar os testes para confirmar que falham**

```bash
cd errly-backend
./mvnw test -pl . -Dtest=GetErrorDetailUseCaseTest -q 2>&1 | tail -20
```

Esperado: FAIL — `GetErrorDetailUseCase` não tem construtor com `ProjectRepositoryPort`.

- [ ] **Step 3: Implementar ownership check em `GetErrorDetailUseCase.java`**

```java
package io.errly.backend.application.usecase.dashboard;

import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.port.ErrorDocumentRepositoryPort;
import io.errly.backend.domain.port.ProjectRepositoryPort;
import org.springframework.stereotype.Component;

@Component
public class GetErrorDetailUseCase {

    private final ErrorDocumentRepositoryPort errorRepo;
    private final ProjectRepositoryPort projectRepo;

    public GetErrorDetailUseCase(ErrorDocumentRepositoryPort errorRepo, ProjectRepositoryPort projectRepo) {
        this.errorRepo = errorRepo;
        this.projectRepo = projectRepo;
    }

    public record Input(String errorId, String userId) {}
    public record Output(ErrorDocument error) {}

    public Output execute(Input input) {
        ErrorDocument doc = errorRepo.findById(input.errorId()).orElse(null);
        if (doc == null) return new Output(null);

        boolean ownsProject = projectRepo.findByUserId(input.userId())
                .stream()
                .anyMatch(p -> p.getId().equals(doc.getProjectId()));

        return new Output(ownsProject ? doc : null);
    }
}
```

- [ ] **Step 4: Atualizar `DashboardController` para passar `userId`**

```java
@GetMapping("/errors/{id}")
public String errorDetail(@PathVariable String id,
                          @AuthenticationPrincipal UserDetails userDetails,
                          Model model) {
    String userId = userRepo.findByEmail(userDetails.getUsername()).orElseThrow().getId();
    var output = getErrorDetailUseCase.execute(new GetErrorDetailUseCase.Input(id, userId));
    if (output.error() != null) model.addAttribute("error", output.error());
    return "error-detail";
}
```

Adicionar `UserRepositoryPort userRepo` como campo e no construtor de `DashboardController`.

- [ ] **Step 5: Rodar os testes**

```bash
./mvnw test -pl . -Dtest=GetErrorDetailUseCaseTest -q 2>&1 | tail -10
```

Esperado: 3 testes passando.

- [ ] **Step 6: Rodar todos os testes para garantir nenhuma regressão**

```bash
./mvnw test -pl . -q 2>&1 | tail -15
```

Esperado: BUILD SUCCESS.

- [ ] **Step 7: Commit**

```bash
git add errly-backend/src/main/java/io/errly/backend/application/usecase/dashboard/GetErrorDetailUseCase.java \
        errly-backend/src/main/java/io/errly/backend/controllers/DashboardController.java \
        errly-backend/src/test/java/io/errly/backend/application/usecase/dashboard/GetErrorDetailUseCaseTest.java
git commit -m "Enforce ownership check on error detail — fix IDOR VUL-09"
```

---

## Task 3: IDOR no dashboard por projectId (VUL-10)

**Files:**
- Modify: `errly-backend/src/main/java/io/errly/backend/application/usecase/dashboard/GetDashboardUseCase.java`
- Modify: `errly-backend/src/test/java/io/errly/backend/application/usecase/dashboard/GetDashboardUseCaseTest.java`

- [ ] **Step 1: Escrever teste falhando**

Adicionar ao `GetDashboardUseCaseTest.java` (manter os testes existentes, adicionar este):

```java
@Test
void ignoresProjectIdThatDoesNotBelongToUser() {
    User user = new User(); user.setId("user-1"); user.setEmail("a@b.com");
    Project ownedProject = new Project(); ownedProject.setId("proj-mine");

    when(userRepo.findByEmail("a@b.com")).thenReturn(Optional.of(user));
    when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.empty());
    when(projectRepo.findByUserId("user-1")).thenReturn(List.of(ownedProject));
    when(errorRepo.findByProjectIdOrderByLastSeenAtDesc(any())).thenReturn(List.of());

    // projectId pertence a outro usuário
    GetDashboardUseCase.Output output = useCase.execute(
            new GetDashboardUseCase.Input("a@b.com", "proj-other-user"));

    // deve ignorar o projectId inválido e usar o primeiro projeto do usuário
    assertThat(output.selectedProjectId()).isEqualTo("proj-mine");
}
```

- [ ] **Step 2: Rodar para confirmar que falha**

```bash
./mvnw test -pl . -Dtest=GetDashboardUseCaseTest#ignoresProjectIdThatDoesNotBelongToUser -q 2>&1 | tail -15
```

Esperado: FAIL — o projectId externo é usado sem validação.

- [ ] **Step 3: Implementar validação de ownership do projectId em `GetDashboardUseCase.java`**

Substituir o bloco de `activeProjectId` (linhas 62-66 do original) por:

```java
List<Project> projects = projectRepo.findByUserId(userId);

// Validar ownership: ignorar projectId que não pertença ao usuário
String activeProjectId = null;
if (input.projectId() != null) {
    boolean owned = projects.stream().anyMatch(p -> p.getId().equals(input.projectId()));
    if (owned) activeProjectId = input.projectId();
}
if (activeProjectId == null && !projects.isEmpty()) {
    activeProjectId = projects.get(0).getId();
}
```

- [ ] **Step 4: Rodar os testes**

```bash
./mvnw test -pl . -Dtest=GetDashboardUseCaseTest -q 2>&1 | tail -10
```

Esperado: todos os testes passando.

- [ ] **Step 5: Commit**

```bash
git add errly-backend/src/main/java/io/errly/backend/application/usecase/dashboard/GetDashboardUseCase.java \
        errly-backend/src/test/java/io/errly/backend/application/usecase/dashboard/GetDashboardUseCaseTest.java
git commit -m "Validate projectId ownership in dashboard — fix IDOR VUL-10"
```

---

## Task 4: Validação de payload na ingestão — DTO (VUL-02)

**Files:**
- Create: `errly-backend/src/main/java/io/errly/backend/boundaries/IngestErrorRequest.java`
- Modify: `errly-backend/src/main/java/io/errly/backend/boundaries/ErrorIngestionBoundary.java`
- Modify: `errly-backend/src/main/java/io/errly/backend/application/usecase/ingestion/IngestErrorUseCase.java`

- [ ] **Step 1: Criar DTO `IngestErrorRequest.java`**

```java
package io.errly.backend.boundaries;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.Map;

public record IngestErrorRequest(
        @NotBlank String exceptionClass,
        @NotBlank String message,
        @NotBlank String stacktrace,
        @NotBlank String topClass,
        @NotBlank String topMethod,
        @NotNull Integer topLine,
        Map<String, Object> request,
        Map<String, Object> jvm
) {}
```

- [ ] **Step 2: Atualizar `ErrorIngestionBoundary` para usar o DTO e remover o log**

```java
@PostMapping
public ResponseEntity<Void> ingest(
        @RequestHeader("X-API-Key") String apiKey,
        @RequestBody @Valid IngestErrorRequest payload) {

    if (apiKey == null || apiKey.length() < 8) {
        return ResponseEntity.status(401).build();
    }

    String prefix = apiKey.substring(0, 8);
    var matchedKey = apiKeyRepo.findByKeyPrefix(prefix)
        .filter(k -> encoder.matches(apiKey, k.getKeyHash()));

    if (matchedKey.isEmpty()) {
        return ResponseEntity.status(401).build();
    }

    var key = matchedKey.get();
    String projectId = key.getProject().getId();
    String userId = key.getProject().getUser().getId();

    Plan plan = subscriptionRepo.findByUserId(userId)
        .map(Subscription::getPlan)
        .orElse(Plan.FREE);

    log.info("INGEST projectId={} class={} method={}", projectId, payload.topClass(), payload.topMethod());
    ingestUseCase.execute(new IngestErrorUseCase.Input(projectId, userId, plan, payload));
    return ResponseEntity.accepted().build();
}

@ExceptionHandler(org.springframework.web.bind.MethodArgumentNotValidException.class)
public ResponseEntity<Map<String, Object>> handleValidation(
        org.springframework.web.bind.MethodArgumentNotValidException ex) {
    String msg = ex.getBindingResult().getFieldErrors().stream()
            .map(e -> e.getField() + ": " + e.getDefaultMessage())
            .findFirst().orElse("invalid request");
    return ResponseEntity.badRequest().body(Map.of("error", msg));
}
```

- [ ] **Step 3: Atualizar `IngestErrorUseCase.Input` para usar o DTO**

Alterar o record `Input` em `IngestErrorUseCase.java`:

```java
public record Input(String projectId, String userId, Plan plan, IngestErrorRequest payload) {}
```

E atualizar o método `execute` para usar `input.payload().topClass()`, `input.payload().topMethod()`, etc. em vez de `payload.get("topClass")`:

```java
public Output execute(Input input) {
    enforceSubscriptionLimit.execute(new EnforceSubscriptionLimitUseCase.Input(input.userId()));

    IngestErrorRequest payload = input.payload();
    String topClass  = payload.topClass();
    String topMethod = payload.topMethod();
    int    topLine   = payload.topLine();

    String outboundBody = payload.request() != null ? (String) payload.request().get("outboundBody") : null;
    String inboundBody  = payload.request() != null ? (String) payload.request().get("inboundBody")  : null;

    // resto do método igual, mas usando payload.exceptionClass(), payload.message(), etc.
    // na criação do novo ErrorDocument:
    doc.setExceptionClass(payload.exceptionClass());
    doc.setMessage(payload.message());
    doc.setStacktrace(payload.stacktrace());
    // ...demais campos igual ao original
}
```

- [ ] **Step 4: Rodar todos os testes**

```bash
./mvnw test -pl . -q 2>&1 | tail -15
```

Esperado: BUILD SUCCESS.

- [ ] **Step 5: Commit**

```bash
git add errly-backend/src/main/java/io/errly/backend/boundaries/IngestErrorRequest.java \
        errly-backend/src/main/java/io/errly/backend/boundaries/ErrorIngestionBoundary.java \
        errly-backend/src/main/java/io/errly/backend/application/usecase/ingestion/IngestErrorUseCase.java
git commit -m "Replace Map payload with validated DTO, remove sensitive log — fix VUL-02 VUL-03"
```

---

## Task 5: Truncar request bodies para evitar abuso de storage (VUL-04)

**Files:**
- Modify: `errly-backend/src/main/java/io/errly/backend/application/usecase/ingestion/IngestErrorUseCase.java`
- Modify: `errly-backend/src/test/java/io/errly/backend/application/usecase/ingestion/IngestErrorUseCaseTest.java`

- [ ] **Step 1: Escrever teste falhando**

Adicionar ao `IngestErrorUseCaseTest.java`:

```java
@Test
void truncatesBodyLargerThan10KB() {
    String largeBody = "x".repeat(15_000);
    // montar input com inboundBody grande
    // verificar que o body salvo tem no máximo 10240 chars
    // (setup igual aos outros testes do arquivo — ver setUp existente)
    IngestErrorRequest payload = new IngestErrorRequest(
            "com.example.Ex", "msg", "stack", "com.example.Cls", "method", 1,
            Map.of("inboundBody", largeBody), null);
    // capturar o doc salvo via ArgumentCaptor
    // assertThat(savedDoc.getInboundRequestBodies().get(0)).hasSize(10240);
}
```

> Adaptar o setup ao padrão do `IngestErrorUseCaseTest` existente — usar `ArgumentCaptor<ErrorDocument>` para capturar o que é salvo no `errorRepo`.

- [ ] **Step 2: Rodar para confirmar falha**

```bash
./mvnw test -pl . -Dtest=IngestErrorUseCaseTest -q 2>&1 | tail -15
```

Esperado: FAIL.

- [ ] **Step 3: Implementar truncamento em `IngestErrorUseCase`**

Adicionar constante e método helper:

```java
private static final int MAX_BODY_SIZE = 10_240; // 10KB

private String truncate(String s) {
    if (s == null) return null;
    return s.length() <= MAX_BODY_SIZE ? s : s.substring(0, MAX_BODY_SIZE);
}
```

Aplicar `truncate()` ao `outboundBody` e `inboundBody` antes de qualquer uso:

```java
String outboundBody = truncate(payload.request() != null ? (String) payload.request().get("outboundBody") : null);
String inboundBody  = truncate(payload.request() != null ? (String) payload.request().get("inboundBody")  : null);
```

- [ ] **Step 4: Rodar os testes**

```bash
./mvnw test -pl . -Dtest=IngestErrorUseCaseTest -q 2>&1 | tail -10
```

Esperado: BUILD SUCCESS.

- [ ] **Step 5: Commit**

```bash
git add errly-backend/src/main/java/io/errly/backend/application/usecase/ingestion/IngestErrorUseCase.java \
        errly-backend/src/test/java/io/errly/backend/application/usecase/ingestion/IngestErrorUseCaseTest.java
git commit -m "Truncate request bodies at 10KB to prevent storage abuse — fix VUL-04"
```

---

## Task 6: Validação de email e senha no registro (VUL-07)

**Files:**
- Modify: `errly-backend/src/main/java/io/errly/backend/application/usecase/auth/RegisterUserUseCase.java`
- Modify: `errly-backend/src/test/java/io/errly/backend/application/usecase/auth/RegisterUserUseCaseTest.java`

- [ ] **Step 1: Escrever testes falhando**

Adicionar ao `RegisterUserUseCaseTest.java`:

```java
@Test
void rejectsInvalidEmail() {
    when(userRepo.findByEmail("not-an-email")).thenReturn(Optional.empty());

    assertThatThrownBy(() -> useCase.execute(new RegisterUserUseCase.Input("not-an-email", "validPass1")))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("email");
}

@Test
void rejectsEmptyPassword() {
    when(userRepo.findByEmail("a@b.com")).thenReturn(Optional.empty());

    assertThatThrownBy(() -> useCase.execute(new RegisterUserUseCase.Input("a@b.com", "")))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("password");
}

@Test
void rejectsPasswordShorterThan8Chars() {
    when(userRepo.findByEmail("a@b.com")).thenReturn(Optional.empty());

    assertThatThrownBy(() -> useCase.execute(new RegisterUserUseCase.Input("a@b.com", "abc123")))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("password");
}
```

- [ ] **Step 2: Rodar para confirmar falha**

```bash
./mvnw test -pl . -Dtest=RegisterUserUseCaseTest -q 2>&1 | tail -15
```

Esperado: 3 novos testes falhando.

- [ ] **Step 3: Implementar validação no início do `execute` em `RegisterUserUseCase.java`**

Adicionar ao início do método `execute`, antes da checagem de email duplicado:

```java
public Output execute(Input input) {
    if (input.email() == null || !input.email().matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) {
        throw new IllegalArgumentException("Invalid email format");
    }
    if (input.password() == null || input.password().length() < 8) {
        throw new IllegalArgumentException("Password must be at least 8 characters");
    }

    userRepository.findByEmail(input.email()).ifPresent(u -> {
        throw new IllegalArgumentException("Email already registered");
    });
    // ... resto igual
}
```

- [ ] **Step 4: Rodar os testes**

```bash
./mvnw test -pl . -Dtest=RegisterUserUseCaseTest -q 2>&1 | tail -10
```

Esperado: todos os testes passando.

- [ ] **Step 5: Commit**

```bash
git add errly-backend/src/main/java/io/errly/backend/application/usecase/auth/RegisterUserUseCase.java \
        errly-backend/src/test/java/io/errly/backend/application/usecase/auth/RegisterUserUseCaseTest.java
git commit -m "Validate email format and minimum password length on register — fix VUL-07"
```

---

## Task 7: Reabilitar CSRF e adicionar headers de segurança HTTP (VUL-05, VUL-16)

**Files:**
- Modify: `errly-backend/src/main/java/io/errly/backend/config/SecurityConfig.java`

- [ ] **Step 1: Atualizar `SecurityConfig.java`**

```java
package io.errly.backend.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@ConditionalOnWebApplication
public class SecurityConfig {

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            .csrf(csrf -> csrf
                .ignoringRequestMatchers("/api/errors", "/projects/*/alerts")
            )
            .headers(headers -> headers
                .contentSecurityPolicy(csp ->
                    csp.policyDirectives("default-src 'self'; script-src 'self' 'unsafe-inline'; style-src 'self' 'unsafe-inline'"))
                .frameOptions(frame -> frame.deny())
            )
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/api/errors").permitAll()
                .requestMatchers("/auth/login", "/auth/register").permitAll()
                .anyRequest().authenticated()
            )
            .formLogin(form -> form
                .loginPage("/auth/login")
                .loginProcessingUrl("/auth/login")
                .defaultSuccessUrl("/dashboard", true)
                .failureUrl("/auth/login?error=true")
                .usernameParameter("email")
                .passwordParameter("password")
                .permitAll()
            )
            .logout(logout -> logout
                .logoutUrl("/auth/logout")
                .logoutSuccessUrl("/auth/login")
                .permitAll()
            );
        return http.build();
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }
}
```

> Nota: `/projects/*/alerts` é o endpoint REST autenticado por sessão mas chamado via fetch JS — o CSRF token precisa ser incluído pelo frontend ou excluído aqui. Por ser uma API REST chamada pelo próprio domínio via fetch, a exclusão é aceitável enquanto o `SameSite=strict` no cookie estiver ativo (configurado na Task 1).

- [ ] **Step 2: Adicionar CSRF token nos formulários Thymeleaf**

Os formulários `auth/login.html` e `auth/register.html` e `project/new.html` precisam ter o token. O Thymeleaf com `th:action` injeta automaticamente — verificar que todos os formulários usam `th:action` em vez de `action`.

```bash
grep -r "action=" errly-backend/src/main/resources/templates/ | grep -v "th:action"
```

Esperado: nenhuma linha (todos os formulários já usam `th:action`). Se houver, corrigir para `th:action`.

- [ ] **Step 3: Rodar todos os testes**

```bash
./mvnw test -pl . -q 2>&1 | tail -15
```

Esperado: BUILD SUCCESS. Se algum teste de controller falhar por CSRF, adicionar `.with(csrf())` nos testes que fazem POST via `MockMvc`.

- [ ] **Step 4: Commit**

```bash
git add errly-backend/src/main/java/io/errly/backend/config/SecurityConfig.java
git commit -m "Re-enable CSRF protection and add CSP header — fix VUL-05 VUL-16"
```

---

## Task 8: Rate limiting no login e na ingestão (VUL-01, VUL-06)

**Files:**
- Modify: `errly-backend/pom.xml`
- Create: `errly-backend/src/main/java/io/errly/backend/config/RateLimitingConfig.java`
- Create: `errly-backend/src/main/java/io/errly/backend/config/LoginRateLimitInterceptor.java`
- Modify: `errly-backend/src/main/java/io/errly/backend/config/ErrlyBackendConfig.java`
- Modify: `errly-backend/src/main/java/io/errly/backend/boundaries/ErrorIngestionBoundary.java`

- [ ] **Step 1: Adicionar dependência bucket4j ao `pom.xml`**

Dentro de `<dependencies>`:

```xml
<dependency>
    <groupId>com.github.vladimir-bukhtoyarov</groupId>
    <artifactId>bucket4j-core</artifactId>
    <version>8.10.1</version>
</dependency>
```

- [ ] **Step 2: Criar `RateLimitingConfig.java`**

```java
package io.errly.backend.config;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.Refill;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class RateLimitingConfig {

    private final ConcurrentHashMap<String, Bucket> loginBuckets = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Bucket> ingestBuckets = new ConcurrentHashMap<>();

    public Bucket loginBucketFor(String ip) {
        return loginBuckets.computeIfAbsent(ip, k ->
            Bucket.builder()
                .addLimit(Bandwidth.classic(10, Refill.intervally(10, Duration.ofMinutes(1))))
                .build()
        );
    }

    public Bucket ingestBucketFor(String apiKeyPrefix) {
        return ingestBuckets.computeIfAbsent(apiKeyPrefix, k ->
            Bucket.builder()
                .addLimit(Bandwidth.classic(100, Refill.intervally(100, Duration.ofMinutes(1))))
                .build()
        );
    }
}
```

- [ ] **Step 3: Criar `LoginRateLimitInterceptor.java`**

```java
package io.errly.backend.config;

import io.github.bucket4j.Bucket;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
public class LoginRateLimitInterceptor implements HandlerInterceptor {

    private final RateLimitingConfig rateLimitingConfig;

    public LoginRateLimitInterceptor(RateLimitingConfig rateLimitingConfig) {
        this.rateLimitingConfig = rateLimitingConfig;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        if ("POST".equals(request.getMethod()) && request.getRequestURI().equals("/auth/login")) {
            String ip = request.getRemoteAddr();
            Bucket bucket = rateLimitingConfig.loginBucketFor(ip);
            if (!bucket.tryConsume(1)) {
                response.setStatus(429);
                response.getWriter().write("Too many login attempts. Try again in a minute.");
                return false;
            }
        }
        return true;
    }
}
```

- [ ] **Step 4: Registrar o interceptor em `ErrlyBackendConfig.java`**

Adicionar implementação de `WebMvcConfigurer` e override de `addInterceptors`:

```java
// adicionar import e implements WebMvcConfigurer
@Autowired
private LoginRateLimitInterceptor loginRateLimitInterceptor;

@Override
public void addInterceptors(InterceptorRegistry registry) {
    registry.addInterceptor(loginRateLimitInterceptor);
}
```

- [ ] **Step 5: Aplicar rate limiting por API key em `ErrorIngestionBoundary`**

Adicionar `RateLimitingConfig` como dependência e checar antes de processar:

```java
// após validação da API key, antes de chamar ingestUseCase:
Bucket bucket = rateLimitingConfig.ingestBucketFor(prefix);
if (!bucket.tryConsume(1)) {
    return ResponseEntity.status(429).build();
}
```

- [ ] **Step 6: Rodar todos os testes**

```bash
./mvnw test -pl . -q 2>&1 | tail -15
```

Esperado: BUILD SUCCESS.

- [ ] **Step 7: Commit**

```bash
git add errly-backend/pom.xml \
        errly-backend/src/main/java/io/errly/backend/config/RateLimitingConfig.java \
        errly-backend/src/main/java/io/errly/backend/config/LoginRateLimitInterceptor.java \
        errly-backend/src/main/java/io/errly/backend/config/ErrlyBackendConfig.java \
        errly-backend/src/main/java/io/errly/backend/boundaries/ErrorIngestionBoundary.java
git commit -m "Add rate limiting to login (10/min) and ingest (100/min) — fix VUL-01 VUL-06"
```

---

## Task 9: 404 uniforme em `ProjectAlertBoundary` (VUL-12)

**Files:**
- Modify: `errly-backend/src/main/java/io/errly/backend/boundaries/ProjectAlertBoundary.java`

- [ ] **Step 1: Unificar resposta de erro**

```java
@PatchMapping("/{id}/alerts")
public ResponseEntity<Void> updateAlertSettings(
        @PathVariable String id,
        @RequestBody @Valid UpdateAlertSettingsRequest request,
        @AuthenticationPrincipal UserDetails userDetails) {

    String userId = userRepo.findByEmail(userDetails.getUsername()).orElseThrow().getId();
    try {
        updateAlertSettingsUseCase.execute(
            new UpdateAlertSettingsUseCase.Input(id, userId, request.isAlertEmailsEnabled(),
                request.getAlertEmails() != null ? request.getAlertEmails() : List.of())
        );
        return ResponseEntity.ok().build();
    } catch (IllegalArgumentException | SecurityException e) {
        // retornar 404 em ambos os casos — não revelar existência de projetos alheios
        return ResponseEntity.notFound().build();
    }
}
```

- [ ] **Step 2: Rodar todos os testes**

```bash
./mvnw test -pl . -q 2>&1 | tail -15
```

Esperado: BUILD SUCCESS.

- [ ] **Step 3: Commit**

```bash
git add errly-backend/src/main/java/io/errly/backend/boundaries/ProjectAlertBoundary.java
git commit -m "Return 404 for both missing and unauthorized projects — fix VUL-12"
```

---

## Task 10: IDs aleatórios para ErrorDocument (VUL-11)

**Files:**
- Modify: `errly-backend/src/main/java/io/errly/backend/domain/ErrorDocument.java`

- [ ] **Step 1: Gerar UUID aleatório no construtor de `ErrorDocument`**

```java
import java.util.UUID;

@Document(collection = "errors")
public class ErrorDocument {

    @Id
    private String id = UUID.randomUUID().toString();

    // resto igual
}
```

- [ ] **Step 2: Rodar todos os testes**

```bash
./mvnw test -pl . -q 2>&1 | tail -15
```

Esperado: BUILD SUCCESS.

- [ ] **Step 3: Commit**

```bash
git add errly-backend/src/main/java/io/errly/backend/domain/ErrorDocument.java
git commit -m "Use random UUID for ErrorDocument IDs to prevent enumeration — fix VUL-11"
```

---

## Verificação final

- [ ] **Rodar suite completa de testes**

```bash
./mvnw test -pl errly-backend -q 2>&1 | tail -20
```

Esperado: BUILD SUCCESS, zero falhas.

- [ ] **Checar que não há credenciais hardcoded no repositório**

```bash
git grep -n "rgpi\|pktx\|mcls\|rvik\|password: errly" -- "*.yml" "*.yaml" "*.properties"
```

Esperado: nenhuma linha encontrada.

- [ ] **Checar que CSRF está ativo nos formulários**

```bash
grep -r "th:action" errly-backend/src/main/resources/templates/auth/ errly-backend/src/main/resources/templates/project/
```

Esperado: todos os formulários usam `th:action`.

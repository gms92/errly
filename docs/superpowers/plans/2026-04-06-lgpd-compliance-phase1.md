# LGPD Compliance — Fase 1 — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Implementar os três requisitos técnicos obrigatórios de LGPD pré-lançamento: mascaramento server-side de bodies sensíveis, retenção automática de errors via TTL no MongoDB, e exclusão completa de conta de usuário.

**Architecture:** O `BodyMaskingService` é chamado dentro de `IngestErrorUseCase` antes de qualquer `save()`. O campo `expiresAt` no `ErrorDocument` é calculado com base no plano do usuário e indexado com TTL no MongoDB. O `DeleteAccountUseCase` orquestra a deleção em cascata (MongoDB → JPA) dentro de uma transação Postgres.

**Tech Stack:** Java 21, Spring Boot, Spring Data JPA (PostgreSQL), Spring Data MongoDB, JUnit 5, Mockito, Jackson ObjectMapper

---

## File Map

**Criar:**
- `errly-backend/src/main/java/io/errly/backend/application/service/BodyMaskingService.java`
- `errly-backend/src/test/java/io/errly/backend/application/service/BodyMaskingServiceTest.java`
- `errly-backend/src/main/java/io/errly/backend/application/usecase/account/DeleteAccountUseCase.java`
- `errly-backend/src/test/java/io/errly/backend/application/usecase/account/DeleteAccountUseCaseTest.java`
- `errly-backend/src/main/java/io/errly/backend/controllers/AccountController.java`
- `errly-backend/src/main/resources/templates/account/settings.html`

**Modificar:**
- `errly-backend/src/main/java/io/errly/backend/domain/PlanLimits.java` — adicionar constantes de retenção
- `errly-backend/src/main/java/io/errly/backend/domain/ErrorDocument.java` — adicionar campo `expiresAt`
- `errly-backend/src/main/java/io/errly/backend/domain/port/ErrorDocumentRepositoryPort.java` — adicionar `deleteByProjectId`
- `errly-backend/src/main/java/io/errly/backend/domain/port/ApiKeyRepositoryPort.java` — adicionar `deleteByProjectId`
- `errly-backend/src/main/java/io/errly/backend/domain/port/ProjectRepositoryPort.java` — adicionar `deleteByUserId` e `deleteById`
- `errly-backend/src/main/java/io/errly/backend/domain/port/UserRepositoryPort.java` — adicionar `deleteById`
- `errly-backend/src/main/java/io/errly/backend/domain/port/SubscriptionRepositoryPort.java` — adicionar `deleteByUserId`
- `errly-backend/src/main/java/io/errly/backend/repository/ErrorDocumentRepository.java` — adicionar `deleteByProjectId`
- `errly-backend/src/main/java/io/errly/backend/repository/ApiKeyRepository.java` — adicionar `deleteByProject_Id`
- `errly-backend/src/main/java/io/errly/backend/repository/ProjectRepository.java` — adicionar `deleteByUserId`
- `errly-backend/src/main/java/io/errly/backend/repository/SubscriptionRepository.java` — adicionar `deleteByUserId`
- `errly-backend/src/main/java/io/errly/backend/infrastructure/persistence/MongoErrorDocumentRepository.java`
- `errly-backend/src/main/java/io/errly/backend/infrastructure/persistence/JpaApiKeyRepository.java`
- `errly-backend/src/main/java/io/errly/backend/infrastructure/persistence/JpaProjectRepository.java`
- `errly-backend/src/main/java/io/errly/backend/infrastructure/persistence/JpaUserRepository.java`
- `errly-backend/src/main/java/io/errly/backend/infrastructure/persistence/JpaSubscriptionRepository.java`
- `errly-backend/src/main/java/io/errly/backend/application/usecase/ingestion/IngestErrorUseCase.java`
- `errly-backend/src/test/java/io/errly/backend/application/usecase/ingestion/IngestErrorUseCaseTest.java`
- `errly-backend/src/main/resources/application.yml` — habilitar MongoDB auto-index-creation
- `errly-backend/src/main/resources/templates/dashboard.html` — adicionar link "Conta" no nav

---

## Task 1: BodyMaskingService

**Files:**
- Create: `errly-backend/src/main/java/io/errly/backend/application/service/BodyMaskingService.java`
- Create: `errly-backend/src/test/java/io/errly/backend/application/service/BodyMaskingServiceTest.java`

- [ ] **Step 1: Escrever o teste**

```java
// errly-backend/src/test/java/io/errly/backend/application/service/BodyMaskingServiceTest.java
package io.errly.backend.application.service;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.assertj.core.api.Assertions.assertThat;

class BodyMaskingServiceTest {

    BodyMaskingService service = new BodyMaskingService();

    @Test
    void masks_known_sensitive_field() {
        String input = "{\"email\":\"user@example.com\",\"password\":\"abc123\"}";
        String result = service.mask(input);
        assertThat(result).contains("\"password\":\"[MASKED]\"");
        assertThat(result).contains("\"email\":\"user@example.com\"");
    }

    @Test
    void masks_cpf() {
        String input = "{\"cpf\":\"123.456.789-00\",\"name\":\"João\"}";
        String result = service.mask(input);
        assertThat(result).contains("\"cpf\":\"[MASKED]\"");
        assertThat(result).contains("\"name\":\"João\"");
    }

    @Test
    void masks_case_insensitively() {
        String input = "{\"Password\":\"secret\",\"TOKEN\":\"abc\"}";
        String result = service.mask(input);
        assertThat(result).contains("[MASKED]");
        assertThat(result).doesNotContain("secret");
        assertThat(result).doesNotContain("abc");
    }

    @Test
    void returns_non_json_for_non_json_body() {
        String result = service.mask("form=data&password=123");
        assertThat(result).isEqualTo("[non-JSON body omitted]");
    }

    @Test
    void handles_null() {
        assertThat(service.mask(null)).isNull();
    }

    @Test
    void handles_blank() {
        assertThat(service.mask("")).isEqualTo("");
    }

    @Test
    void maskAll_masks_each_body_in_list() {
        List<String> bodies = List.of(
            "{\"password\":\"x\"}",
            "{\"token\":\"y\"}",
            "{\"name\":\"João\"}"
        );
        List<String> result = service.maskAll(bodies);
        assertThat(result.get(0)).contains("[MASKED]");
        assertThat(result.get(1)).contains("[MASKED]");
        assertThat(result.get(2)).contains("João");
    }

    @Test
    void maskAll_with_null_list_returns_empty() {
        assertThat(service.maskAll(null)).isEmpty();
    }
}
```

- [ ] **Step 2: Rodar o teste para confirmar que falha**

```bash
cd /home/guibushido/MyProjects/errly/errly-backend && mvn test -Dtest=BodyMaskingServiceTest -q 2>&1 | tail -5
```

Esperado: `COMPILATION ERROR` ou `ClassNotFoundException` — a classe ainda não existe.

- [ ] **Step 3: Implementar o BodyMaskingService**

```java
// errly-backend/src/main/java/io/errly/backend/application/service/BodyMaskingService.java
package io.errly.backend.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class BodyMaskingService {

    private static final String MASKED = "[MASKED]";
    private static final String NON_JSON = "[non-JSON body omitted]";

    private static final Set<String> SENSITIVE_FIELDS = Set.of(
        "password", "senha", "token", "secret", "apikey", "api_key",
        "authorization", "cpf", "cnpj", "rg", "cartao", "card",
        "cvv", "pan", "ssn", "credit_card"
    );

    private final ObjectMapper objectMapper = new ObjectMapper();

    public String mask(String body) {
        if (body == null) return null;
        if (body.isBlank()) return body;
        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> parsed = objectMapper.readValue(body, Map.class);
            Map<String, Object> masked = maskMap(parsed);
            return objectMapper.writeValueAsString(masked);
        } catch (Exception e) {
            return NON_JSON;
        }
    }

    public List<String> maskAll(List<String> bodies) {
        if (bodies == null) return List.of();
        return bodies.stream().map(this::mask).collect(Collectors.toList());
    }

    private Map<String, Object> maskMap(Map<String, Object> map) {
        return map.entrySet().stream().collect(Collectors.toMap(
            Map.Entry::getKey,
            e -> SENSITIVE_FIELDS.contains(e.getKey().toLowerCase()) ? MASKED : e.getValue()
        ));
    }
}
```

- [ ] **Step 4: Rodar os testes para confirmar que passam**

```bash
cd /home/guibushido/MyProjects/errly/errly-backend && mvn test -Dtest=BodyMaskingServiceTest -q 2>&1 | tail -5
```

Esperado: `BUILD SUCCESS`

- [ ] **Step 5: Commit**

```bash
cd /home/guibushido/MyProjects/errly && git add errly-backend/src/main/java/io/errly/backend/application/service/BodyMaskingService.java errly-backend/src/test/java/io/errly/backend/application/service/BodyMaskingServiceTest.java && git commit -m "adiciona BodyMaskingService para mascaramento server-side"
```

---

## Task 2: Retenção — PlanLimits + expiresAt + MongoDB TTL index

**Files:**
- Modify: `errly-backend/src/main/java/io/errly/backend/domain/PlanLimits.java`
- Modify: `errly-backend/src/main/java/io/errly/backend/domain/ErrorDocument.java`
- Modify: `errly-backend/src/main/resources/application.yml`

- [ ] **Step 1: Adicionar constantes de retenção em PlanLimits**

Adicionar ao final da classe, antes do `}` de fechamento:

```java
    public static final int FREE_RETENTION_DAYS     = 7;
    public static final int PRO_RETENTION_DAYS      = 30;
    public static final int BUSINESS_RETENTION_DAYS = 90;

    public static int retentionDaysForPlan(Plan plan) {
        return switch (plan) {
            case FREE     -> FREE_RETENTION_DAYS;
            case PRO      -> PRO_RETENTION_DAYS;
            case BUSINESS -> BUSINESS_RETENTION_DAYS;
        };
    }
```

- [ ] **Step 2: Adicionar campo `expiresAt` ao ErrorDocument**

Adicionar import no topo do arquivo:
```java
import org.springframework.data.mongodb.core.index.Indexed;
```

Adicionar o campo após `lastSpikeAlertAt`:
```java
    @Indexed(expireAfterSeconds = 0)
    private Instant expiresAt;
```

Adicionar getter e setter junto aos outros getters/setters:
```java
    public Instant getExpiresAt() { return expiresAt; }
    public void setExpiresAt(Instant expiresAt) { this.expiresAt = expiresAt; }
```

- [ ] **Step 3: Habilitar auto-index-creation no application.yml**

Adicionar dentro do bloco `spring.data.mongodb`:
```yaml
  data:
    mongodb:
      uri: ${MONGO_URI:mongodb://localhost:27017/errly}
      auto-index-creation: true
```

- [ ] **Step 4: Rodar todos os testes para confirmar que nada quebrou**

```bash
cd /home/guibushido/MyProjects/errly/errly-backend && mvn test -q 2>&1 | tail -10
```

Esperado: `BUILD SUCCESS`

- [ ] **Step 5: Commit**

```bash
cd /home/guibushido/MyProjects/errly && git add errly-backend/src/main/java/io/errly/backend/domain/PlanLimits.java errly-backend/src/main/java/io/errly/backend/domain/ErrorDocument.java errly-backend/src/main/resources/application.yml && git commit -m "adiciona expiresAt no ErrorDocument e constantes de retencao no PlanLimits"
```

---

## Task 3: Integrar mascaramento e expiresAt no IngestErrorUseCase

**Files:**
- Modify: `errly-backend/src/main/java/io/errly/backend/application/usecase/ingestion/IngestErrorUseCase.java`
- Modify: `errly-backend/src/test/java/io/errly/backend/application/usecase/ingestion/IngestErrorUseCaseTest.java`

- [ ] **Step 1: Escrever os testes novos**

Adicionar ao `IngestErrorUseCaseTest.java`. Primeiro, adicionar `BodyMaskingService` ao setup da classe:

No topo, adicionar import:
```java
import io.errly.backend.application.service.BodyMaskingService;
```

Adicionar campo:
```java
    BodyMaskingService bodyMaskingService;
```

No `setUp()`, adicionar após as outras inicializações de mock:
```java
        bodyMaskingService = new BodyMaskingService();
        useCase = new IngestErrorUseCase(errorRepo, llmService, bodyPort, enforceUseCase,
                sendNewErrorAlert, sendSpikeAlert, taskExecutor, bodyMaskingService);
```

Adicionar os novos testes ao final da classe:
```java
    @Test
    void masks_sensitive_fields_in_inbound_body_before_saving() {
        var payload = new IngestErrorRequest(
                "java.lang.Exception", "err", "at Foo.bar(Foo.java:1)",
                "Foo", "bar", 1,
                Map.of("inboundBody", "{\"password\":\"secret\",\"email\":\"a@b.com\"}"),
                null
        );
        when(errorRepo.findByProjectIdAndTopClassAndTopMethodAndTopLine(any(), any(), any(), anyInt()))
                .thenReturn(Optional.empty());

        useCase.execute(new IngestErrorUseCase.Input("proj1", "user1", Plan.FREE, payload));

        verify(bodyPort).pushInboundBody(any(), argThat(body ->
                body.contains("[MASKED]") && !body.contains("secret") && body.contains("a@b.com")
        ));
    }

    @Test
    void masks_sensitive_fields_in_outbound_body_before_saving() {
        var payload = new IngestErrorRequest(
                "java.lang.Exception", "err", "at Foo.bar(Foo.java:1)",
                "Foo", "bar", 1,
                Map.of("outboundBody", "{\"token\":\"abc123\"}"),
                null
        );
        when(errorRepo.findByProjectIdAndTopClassAndTopMethodAndTopLine(any(), any(), any(), anyInt()))
                .thenReturn(Optional.empty());

        useCase.execute(new IngestErrorUseCase.Input("proj1", "user1", Plan.FREE, payload));

        verify(bodyPort).pushOutboundBody(any(), argThat(body ->
                body.contains("[MASKED]") && !body.contains("abc123")
        ));
    }

    @Test
    void sets_expiresAt_on_new_error_document() {
        var payload = basicPayload();
        when(errorRepo.findByProjectIdAndTopClassAndTopMethodAndTopLine(any(), any(), any(), anyInt()))
                .thenReturn(Optional.empty());

        var output = useCase.execute(new IngestErrorUseCase.Input("proj1", "user1", Plan.FREE, payload));

        assertThat(output.document().getExpiresAt()).isNotNull();
        assertThat(output.document().getExpiresAt())
                .isAfter(Instant.now().plus(java.time.Duration.ofDays(6)));
    }

    @Test
    void sets_expiresAt_based_on_plan_for_pro() {
        var payload = basicPayload();
        when(errorRepo.findByProjectIdAndTopClassAndTopMethodAndTopLine(any(), any(), any(), anyInt()))
                .thenReturn(Optional.empty());

        var output = useCase.execute(new IngestErrorUseCase.Input("proj1", "user1", Plan.PRO, payload));

        assertThat(output.document().getExpiresAt())
                .isAfter(Instant.now().plus(java.time.Duration.ofDays(29)));
    }
```

- [ ] **Step 2: Rodar os novos testes para confirmar que falham**

```bash
cd /home/guibushido/MyProjects/errly/errly-backend && mvn test -Dtest=IngestErrorUseCaseTest -q 2>&1 | tail -10
```

Esperado: `COMPILATION ERROR` — construtor não aceita `BodyMaskingService` ainda.

- [ ] **Step 3: Atualizar IngestErrorUseCase**

Adicionar import:
```java
import io.errly.backend.application.service.BodyMaskingService;
import java.time.Duration;
```

Adicionar campo e injeção no construtor (adicionar `BodyMaskingService bodyMaskingService` como último parâmetro do construtor):
```java
    private final BodyMaskingService bodyMaskingService;
```

Atualizar o construtor adicionando o parâmetro:
```java
    public IngestErrorUseCase(ErrorDocumentRepositoryPort errorRepo,
                              LlmServicePort llmService,
                              ErrorDocumentBodyPort bodyPort,
                              EnforceSubscriptionLimitUseCase enforceSubscriptionLimit,
                              SendNewErrorAlertUseCase sendNewErrorAlert,
                              SendSpikeAlertUseCase sendSpikeAlert,
                              @Qualifier("errlyTaskExecutor") TaskExecutor taskExecutor,
                              BodyMaskingService bodyMaskingService) {
        this.errorRepo = errorRepo;
        this.llmService = llmService;
        this.bodyPort = bodyPort;
        this.enforceSubscriptionLimit = enforceSubscriptionLimit;
        this.sendNewErrorAlert = sendNewErrorAlert;
        this.sendSpikeAlert = sendSpikeAlert;
        this.taskExecutor = taskExecutor;
        this.bodyMaskingService = bodyMaskingService;
    }
```

Adicionar método privado ao final da classe:
```java
    private Instant computeExpiresAt(Plan plan, Instant from) {
        return from.plus(Duration.ofDays(PlanLimits.retentionDaysForPlan(plan)));
    }
```

No método `execute()`, localizar onde `outboundBody` e `inboundBody` são extraídos (linhas ~70-71) e aplicar mascaramento:

Substituir:
```java
        String outboundBody = truncate(requestMap != null ? (String) requestMap.get("outboundBody") : null);
        String inboundBody  = truncate(requestMap != null ? (String) requestMap.get("inboundBody")  : null);
```

Por:
```java
        String outboundBody = bodyMaskingService.mask(truncate(requestMap != null ? (String) requestMap.get("outboundBody") : null));
        String inboundBody  = bodyMaskingService.mask(truncate(requestMap != null ? (String) requestMap.get("inboundBody")  : null));
```

No caminho de documento **existente** (dentro do `if (existing.isPresent())`), adicionar após `doc.setLastSeenAt(Instant.now())`:
```java
            doc.setExpiresAt(computeExpiresAt(input.plan(), doc.getLastSeenAt()));
```

No caminho de documento **novo**, adicionar após `doc.setLastSeenAt(Instant.now())`:
```java
        doc.setExpiresAt(computeExpiresAt(input.plan(), Instant.now()));
```

- [ ] **Step 4: Rodar todos os testes**

```bash
cd /home/guibushido/MyProjects/errly/errly-backend && mvn test -q 2>&1 | tail -10
```

Esperado: `BUILD SUCCESS`

- [ ] **Step 5: Commit**

```bash
cd /home/guibushido/MyProjects/errly && git add errly-backend/src/main/java/io/errly/backend/application/usecase/ingestion/IngestErrorUseCase.java errly-backend/src/test/java/io/errly/backend/application/usecase/ingestion/IngestErrorUseCaseTest.java && git commit -m "integra mascaramento e expiresAt no IngestErrorUseCase"
```

---

## Task 4: Adicionar métodos de deleção nas ports

**Files:**
- Modify: `errly-backend/src/main/java/io/errly/backend/domain/port/ErrorDocumentRepositoryPort.java`
- Modify: `errly-backend/src/main/java/io/errly/backend/domain/port/ApiKeyRepositoryPort.java`
- Modify: `errly-backend/src/main/java/io/errly/backend/domain/port/ProjectRepositoryPort.java`
- Modify: `errly-backend/src/main/java/io/errly/backend/domain/port/UserRepositoryPort.java`
- Modify: `errly-backend/src/main/java/io/errly/backend/domain/port/SubscriptionRepositoryPort.java`

- [ ] **Step 1: Adicionar `deleteByProjectId` ao ErrorDocumentRepositoryPort**

```java
    void deleteByProjectId(String projectId);
```

- [ ] **Step 2: Adicionar `deleteByProjectId` ao ApiKeyRepositoryPort**

```java
    void deleteByProjectId(String projectId);
```

- [ ] **Step 3: Adicionar métodos ao ProjectRepositoryPort**

```java
    void deleteById(String id);
    void deleteByUserId(String userId);
```

- [ ] **Step 4: Adicionar `deleteById` ao UserRepositoryPort**

```java
    void deleteById(String id);
```

- [ ] **Step 5: Adicionar `deleteByUserId` ao SubscriptionRepositoryPort**

```java
    void deleteByUserId(String userId);
```

- [ ] **Step 6: Rodar os testes (devem falhar por implementações faltando)**

```bash
cd /home/guibushido/MyProjects/errly/errly-backend && mvn test -q 2>&1 | tail -10
```

Esperado: `COMPILATION ERROR` nas implementações de infrastructure.

- [ ] **Step 7: Commit das ports**

```bash
cd /home/guibushido/MyProjects/errly && git add errly-backend/src/main/java/io/errly/backend/domain/port/ && git commit -m "adiciona metodos de delecao nas ports de dominio"
```

---

## Task 5: Implementar deleção na camada de infrastructure

**Files:**
- Modify: `errly-backend/src/main/java/io/errly/backend/repository/ErrorDocumentRepository.java`
- Modify: `errly-backend/src/main/java/io/errly/backend/repository/ApiKeyRepository.java`
- Modify: `errly-backend/src/main/java/io/errly/backend/repository/ProjectRepository.java`
- Modify: `errly-backend/src/main/java/io/errly/backend/repository/SubscriptionRepository.java`
- Modify: `errly-backend/src/main/java/io/errly/backend/infrastructure/persistence/MongoErrorDocumentRepository.java`
- Modify: `errly-backend/src/main/java/io/errly/backend/infrastructure/persistence/JpaApiKeyRepository.java`
- Modify: `errly-backend/src/main/java/io/errly/backend/infrastructure/persistence/JpaProjectRepository.java`
- Modify: `errly-backend/src/main/java/io/errly/backend/infrastructure/persistence/JpaUserRepository.java`
- Modify: `errly-backend/src/main/java/io/errly/backend/infrastructure/persistence/JpaSubscriptionRepository.java`

- [ ] **Step 1: Adicionar `deleteByProjectId` ao ErrorDocumentRepository (Spring Data MongoDB)**

```java
    void deleteByProjectId(String projectId);
```

- [ ] **Step 2: Implementar `deleteByProjectId` no MongoErrorDocumentRepository**

Adicionar import:
```java
import org.springframework.transaction.annotation.Transactional;
```

Adicionar método:
```java
    @Override
    @Transactional
    public void deleteByProjectId(String projectId) {
        springRepo.deleteByProjectId(projectId);
    }
```

- [ ] **Step 3: Adicionar `deleteByProject_Id` ao ApiKeyRepository (Spring Data JPA)**

`ApiKey` tem um campo `Project project` (ManyToOne), então Spring Data JPA usa `Project_Id` para navegar até o id do projeto:

```java
    @org.springframework.transaction.annotation.Transactional
    void deleteByProject_Id(String projectId);
```

- [ ] **Step 4: Implementar `deleteByProjectId` no JpaApiKeyRepository**

```java
    @Override
    @org.springframework.transaction.annotation.Transactional
    public void deleteByProjectId(String projectId) {
        springRepo.deleteByProject_Id(projectId);
    }
```

- [ ] **Step 5: Adicionar `deleteByUserId` ao ProjectRepository**

```java
    @org.springframework.transaction.annotation.Transactional
    void deleteByUserId(String userId);
```

- [ ] **Step 6: Implementar os métodos no JpaProjectRepository**

Adicionar import:
```java
import org.springframework.transaction.annotation.Transactional;
```

Adicionar métodos:
```java
    @Override
    @Transactional
    public void deleteById(String id) {
        springRepo.deleteById(id);
    }

    @Override
    @Transactional
    public void deleteByUserId(String userId) {
        springRepo.deleteByUserId(userId);
    }
```

- [ ] **Step 7: Implementar `deleteById` no JpaUserRepository**

Adicionar import:
```java
import org.springframework.transaction.annotation.Transactional;
```

Adicionar método:
```java
    @Override
    @Transactional
    public void deleteById(String id) {
        springRepo.deleteById(id);
    }
```

- [ ] **Step 8: Adicionar `deleteByUserId` ao SubscriptionRepository**

```java
    @org.springframework.transaction.annotation.Transactional
    void deleteByUserId(String userId);
```

- [ ] **Step 9: Implementar `deleteByUserId` no JpaSubscriptionRepository**

Adicionar import:
```java
import org.springframework.transaction.annotation.Transactional;
```

Adicionar método:
```java
    @Override
    @Transactional
    public void deleteByUserId(String userId) {
        springRepo.deleteByUserId(userId);
    }
```

- [ ] **Step 10: Rodar todos os testes**

```bash
cd /home/guibushido/MyProjects/errly/errly-backend && mvn test -q 2>&1 | tail -10
```

Esperado: `BUILD SUCCESS`

- [ ] **Step 11: Commit**

```bash
cd /home/guibushido/MyProjects/errly && git add errly-backend/src/main/java/io/errly/backend/repository/ errly-backend/src/main/java/io/errly/backend/infrastructure/persistence/ && git commit -m "implementa metodos de delecao na infraestrutura"
```

---

## Task 6: DeleteAccountUseCase

**Files:**
- Create: `errly-backend/src/main/java/io/errly/backend/application/usecase/account/DeleteAccountUseCase.java`
- Create: `errly-backend/src/test/java/io/errly/backend/application/usecase/account/DeleteAccountUseCaseTest.java`

- [ ] **Step 1: Escrever o teste**

```java
// errly-backend/src/test/java/io/errly/backend/application/usecase/account/DeleteAccountUseCaseTest.java
package io.errly.backend.application.usecase.account;

import io.errly.backend.domain.Project;
import io.errly.backend.domain.port.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class DeleteAccountUseCaseTest {

    ProjectRepositoryPort projectRepo;
    ApiKeyRepositoryPort apiKeyRepo;
    ErrorDocumentRepositoryPort errorRepo;
    SubscriptionRepositoryPort subscriptionRepo;
    UserRepositoryPort userRepo;
    DeleteAccountUseCase useCase;

    @BeforeEach
    void setUp() {
        projectRepo = mock(ProjectRepositoryPort.class);
        apiKeyRepo = mock(ApiKeyRepositoryPort.class);
        errorRepo = mock(ErrorDocumentRepositoryPort.class);
        subscriptionRepo = mock(SubscriptionRepositoryPort.class);
        userRepo = mock(UserRepositoryPort.class);
        useCase = new DeleteAccountUseCase(projectRepo, apiKeyRepo, errorRepo, subscriptionRepo, userRepo);
    }

    private Project project(String id) {
        Project p = mock(Project.class);
        when(p.getId()).thenReturn(id);
        return p;
    }

    @Test
    void deletes_api_keys_and_errors_for_each_project() {
        when(projectRepo.findByUserId("user1")).thenReturn(List.of(project("p1"), project("p2")));

        useCase.execute(new DeleteAccountUseCase.Input("user1"));

        verify(apiKeyRepo).deleteByProjectId("p1");
        verify(apiKeyRepo).deleteByProjectId("p2");
        verify(errorRepo).deleteByProjectId("p1");
        verify(errorRepo).deleteByProjectId("p2");
    }

    @Test
    void deletes_projects_subscription_and_user() {
        when(projectRepo.findByUserId("user1")).thenReturn(List.of(project("p1")));

        useCase.execute(new DeleteAccountUseCase.Input("user1"));

        verify(projectRepo).deleteByUserId("user1");
        verify(subscriptionRepo).deleteByUserId("user1");
        verify(userRepo).deleteById("user1");
    }

    @Test
    void works_when_user_has_no_projects() {
        when(projectRepo.findByUserId("user1")).thenReturn(List.of());

        useCase.execute(new DeleteAccountUseCase.Input("user1"));

        verify(apiKeyRepo, never()).deleteByProjectId(any());
        verify(errorRepo, never()).deleteByProjectId(any());
        verify(projectRepo).deleteByUserId("user1");
        verify(subscriptionRepo).deleteByUserId("user1");
        verify(userRepo).deleteById("user1");
    }
}
```

- [ ] **Step 2: Rodar o teste para confirmar que falha**

```bash
cd /home/guibushido/MyProjects/errly/errly-backend && mvn test -Dtest=DeleteAccountUseCaseTest -q 2>&1 | tail -5
```

Esperado: `COMPILATION ERROR` — classe não existe.

- [ ] **Step 3: Implementar DeleteAccountUseCase**

```java
// errly-backend/src/main/java/io/errly/backend/application/usecase/account/DeleteAccountUseCase.java
package io.errly.backend.application.usecase.account;

import io.errly.backend.domain.Project;
import io.errly.backend.domain.port.*;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Component
public class DeleteAccountUseCase {

    private final ProjectRepositoryPort projectRepo;
    private final ApiKeyRepositoryPort apiKeyRepo;
    private final ErrorDocumentRepositoryPort errorRepo;
    private final SubscriptionRepositoryPort subscriptionRepo;
    private final UserRepositoryPort userRepo;

    public DeleteAccountUseCase(ProjectRepositoryPort projectRepo,
                                ApiKeyRepositoryPort apiKeyRepo,
                                ErrorDocumentRepositoryPort errorRepo,
                                SubscriptionRepositoryPort subscriptionRepo,
                                UserRepositoryPort userRepo) {
        this.projectRepo = projectRepo;
        this.apiKeyRepo = apiKeyRepo;
        this.errorRepo = errorRepo;
        this.subscriptionRepo = subscriptionRepo;
        this.userRepo = userRepo;
    }

    public record Input(String userId) {}

    @Transactional
    public void execute(Input input) {
        List<Project> projects = projectRepo.findByUserId(input.userId());
        for (Project project : projects) {
            apiKeyRepo.deleteByProjectId(project.getId());
            errorRepo.deleteByProjectId(project.getId());
        }
        projectRepo.deleteByUserId(input.userId());
        subscriptionRepo.deleteByUserId(input.userId());
        userRepo.deleteById(input.userId());
    }
}
```

- [ ] **Step 4: Rodar os testes**

```bash
cd /home/guibushido/MyProjects/errly/errly-backend && mvn test -Dtest=DeleteAccountUseCaseTest -q 2>&1 | tail -5
```

Esperado: `BUILD SUCCESS`

- [ ] **Step 5: Rodar todos os testes**

```bash
cd /home/guibushido/MyProjects/errly/errly-backend && mvn test -q 2>&1 | tail -10
```

Esperado: `BUILD SUCCESS`

- [ ] **Step 6: Commit**

```bash
cd /home/guibushido/MyProjects/errly && git add errly-backend/src/main/java/io/errly/backend/application/usecase/account/ errly-backend/src/test/java/io/errly/backend/application/usecase/account/ && git commit -m "adiciona DeleteAccountUseCase"
```

---

## Task 7: AccountController + página de configurações

**Files:**
- Create: `errly-backend/src/main/java/io/errly/backend/controllers/AccountController.java`
- Create: `errly-backend/src/main/resources/templates/account/settings.html`
- Modify: `errly-backend/src/main/resources/templates/dashboard.html`

- [ ] **Step 1: Criar o AccountController**

```java
// errly-backend/src/main/java/io/errly/backend/controllers/AccountController.java
package io.errly.backend.controllers;

import io.errly.backend.application.usecase.account.DeleteAccountUseCase;
import io.errly.backend.domain.port.UserRepositoryPort;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
@RequestMapping("/account")
public class AccountController {

    private final DeleteAccountUseCase deleteAccountUseCase;
    private final UserRepositoryPort userRepo;

    public AccountController(DeleteAccountUseCase deleteAccountUseCase, UserRepositoryPort userRepo) {
        this.deleteAccountUseCase = deleteAccountUseCase;
        this.userRepo = userRepo;
    }

    @GetMapping("/settings")
    public String settingsPage(@AuthenticationPrincipal UserDetails userDetails, Model model) {
        model.addAttribute("email", userDetails.getUsername());
        return "account/settings";
    }

    @PostMapping("/delete")
    public String deleteAccount(@RequestParam String confirmEmail,
                                @AuthenticationPrincipal UserDetails userDetails,
                                HttpServletRequest request) {
        if (!confirmEmail.equalsIgnoreCase(userDetails.getUsername())) {
            return "redirect:/account/settings?error=email";
        }
        String userId = userRepo.findByEmail(userDetails.getUsername()).orElseThrow().getId();
        deleteAccountUseCase.execute(new DeleteAccountUseCase.Input(userId));
        request.getSession().invalidate();
        return "redirect:/auth/login?deleted=true";
    }
}
```

- [ ] **Step 2: Criar a página account/settings.html**

```html
<!DOCTYPE html>
<html xmlns:th="http://www.thymeleaf.org">
<head>
    <meta charset="UTF-8">
    <title>Conta — Errly</title>
    <style>
        body { font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", sans-serif; max-width: 640px; margin: 0 auto; padding: 20px; background: #f5f5f5; color: #1a1a1a; }
        nav { display: flex; gap: 12px; align-items: center; background: #fff; padding: 12px 16px; border-radius: 6px; border: 1px solid #ddd; margin-bottom: 24px; }
        nav a { text-decoration: none; color: #0066cc; font-size: 14px; }
        .logout { margin-left: auto; color: #666 !important; font-size: 13px !important; }
        .card { background: #fff; border: 1px solid #e0e0e0; border-radius: 6px; padding: 24px; margin-bottom: 16px; }
        .section-title { font-size: 12px; font-weight: 600; text-transform: uppercase; letter-spacing: 0.6px; color: #999; margin: 0 0 16px 0; }
        .danger-zone { border-color: #cc0000; }
        .danger-zone .section-title { color: #cc0000; }
        .info-row { font-size: 14px; color: #444; margin-bottom: 20px; }
        .info-row span { font-weight: 600; color: #1a1a1a; }
        input[type="email"] { width: 100%; padding: 8px 12px; border: 1px solid #ddd; border-radius: 4px; font-size: 14px; box-sizing: border-box; margin-bottom: 12px; }
        .delete-btn { background: #cc0000; color: #fff; border: none; padding: 10px 20px; border-radius: 4px; font-size: 14px; font-weight: 600; cursor: pointer; }
        .delete-btn:hover { background: #990000; }
        .error-msg { background: #fff0f0; border: 1px solid #ffcccc; color: #cc0000; padding: 10px 14px; border-radius: 4px; font-size: 13px; margin-bottom: 16px; }
        .warning-text { font-size: 13px; color: #666; margin-bottom: 16px; }
        label { display: block; font-size: 13px; color: #444; margin-bottom: 6px; }
    </style>
</head>
<body>
    <nav>
        <strong>Errly</strong>
        <a href="/dashboard">Dashboard</a>
        <a href="/auth/logout" class="logout">Logout</a>
    </nav>

    <div th:if="${param.error != null}" class="error-msg">
        Email de confirmação incorreto. Por favor, tente novamente.
    </div>

    <div class="card">
        <p class="section-title">Sua Conta</p>
        <div class="info-row">Email: <span th:text="${email}"></span></div>
    </div>

    <div class="card danger-zone">
        <p class="section-title">Zona de Perigo</p>
        <p class="warning-text">
            Excluir sua conta é uma ação <strong>permanente e irreversível</strong>.
            Todos os seus projetos, API keys e errors registrados serão apagados definitivamente.
        </p>
        <form th:action="@{/account/delete}" method="post">
            <label for="confirmEmail">Digite seu email para confirmar:</label>
            <input type="email" id="confirmEmail" name="confirmEmail"
                   th:placeholder="${email}" required>
            <button type="submit" class="delete-btn">Excluir minha conta</button>
        </form>
    </div>
</body>
</html>
```

- [ ] **Step 4: Adicionar link "Conta" no nav do dashboard.html**

Localizar no `dashboard.html`:
```html
        <a href="/auth/logout" class="logout">Logout</a>
```

Substituir por:
```html
        <a href="/account/settings">Conta</a>
        <a href="/auth/logout" class="logout">Logout</a>
```

- [ ] **Step 5: Adicionar mensagem de conta excluída na página de login**

No `errly-backend/src/main/resources/templates/auth/login.html`, localizar onde o erro de login é exibido e adicionar após:

```html
    <div th:if="${param.deleted != null}" style="background:#e6f4ea;border:1px solid #b7dfbf;color:#2d6a3f;padding:10px 14px;border-radius:4px;font-size:13px;margin-bottom:16px;">
        Conta excluída com sucesso.
    </div>
```

- [ ] **Step 6: Rodar todos os testes**

```bash
cd /home/guibushido/MyProjects/errly/errly-backend && mvn test -q 2>&1 | tail -10
```

Esperado: `BUILD SUCCESS`

- [ ] **Step 7: Commit**

```bash
cd /home/guibushido/MyProjects/errly && git add errly-backend/src/main/java/io/errly/backend/controllers/AccountController.java errly-backend/src/main/resources/templates/account/ errly-backend/src/main/resources/templates/dashboard.html errly-backend/src/main/resources/templates/auth/login.html && git commit -m "adiciona pagina de configuracoes de conta e exclusao de conta"
```

---

## Verificação Final

- [ ] **Rodar todos os testes do projeto**

```bash
cd /home/guibushido/MyProjects/errly/errly-backend && mvn test -q 2>&1 | tail -10
```

Esperado: `BUILD SUCCESS` com todos os testes passando.

- [ ] **Verificar que nenhum arquivo sensível foi comprometido**

Confirmar que:
- `BodyMaskingService` está sendo injetado em `IngestErrorUseCase`
- `ErrorDocument` tem o campo `expiresAt`
- `application.yml` tem `auto-index-creation: true`
- `AccountController` existe e o endpoint `POST /account/delete` está mapeado
- `DeleteAccountUseCase` é transacional

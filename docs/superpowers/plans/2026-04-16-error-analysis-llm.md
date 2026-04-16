# Error Analysis with LLM Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Generate a single structured English diagnosis for each newly ingested error, persist it on the `ErrorDocument`, and render it in the error detail page without letting LLM failures break ingestion.

**Architecture:** Keep `IngestErrorUseCase` as the trigger point, but move prompt-building, OpenAI request/response handling, and validation into focused infrastructure classes behind `LlmServicePort`. Persist structured analysis fields directly on `ErrorDocument`, use OpenAI `gpt-5.4-mini` as the initial provider, and preserve provider-swappability by keeping the use case dependent only on the port.

**Tech Stack:** Spring Boot 3.2, MongoDB document model, Thymeleaf, Jackson, RestTemplate, JUnit 5, Mockito

---

## File Structure

### Modify

- `errly-backend/pom.xml`
  Add a validation dependency only if needed by the chosen parser path; avoid unnecessary libraries if Jackson + manual validation is enough.
- `errly-backend/src/main/resources/application.yml`
  Add `errly.llm.*` properties for feature flag, provider, model, timeout, base URL, API key env binding, and input truncation.
- `errly-backend/src/main/java/io/errly/backend/domain/ErrorDocument.java`
  Persist explicit analysis fields and status metadata used by the UI.
- `errly-backend/src/main/java/io/errly/backend/domain/port/LlmServicePort.java`
  Change the contract from free-text analysis to structured analysis result plus existing body-pattern support.
- `errly-backend/src/main/java/io/errly/backend/application/usecase/ingestion/IngestErrorUseCase.java`
  Save structured analysis on new errors, set `failed/skipped` statuses safely, and keep ingestion resilient.
- `errly-backend/src/main/java/io/errly/backend/infrastructure/llm/StubLlmService.java`
  Return a structured `skipped` result instead of placeholder prose for the main error analysis path.
- `errly-backend/src/main/resources/templates/error-detail.html`
  Replace the single text block with sectioned rendering driven by structured fields and status.
- `errly-backend/src/test/java/io/errly/backend/application/usecase/ingestion/IngestErrorUseCaseTest.java`
  Update mocks and assertions for structured analysis behavior and failure handling.

### Create

- `errly-backend/src/main/java/io/errly/backend/domain/ErrorAnalysisStatus.java`
  Enum for `COMPLETED`, `FAILED`, `SKIPPED`.
- `errly-backend/src/main/java/io/errly/backend/domain/ErrorAnalysisResult.java`
  Structured analysis DTO returned by `LlmServicePort`.
- `errly-backend/src/main/java/io/errly/backend/infrastructure/llm/LlmProperties.java`
  Configuration properties for provider/model/timeout/base URL/API key/input limits.
- `errly-backend/src/main/java/io/errly/backend/infrastructure/llm/ErrorAnalysisPromptFactory.java`
  Build the prompt payload from sanitized `ErrorDocument` data.
- `errly-backend/src/main/java/io/errly/backend/infrastructure/llm/ErrorAnalysisValidator.java`
  Parse and validate JSON returned by the model.
- `errly-backend/src/main/java/io/errly/backend/infrastructure/llm/OpenAiResponsesClient.java`
  Encapsulate the HTTP call to OpenAI Responses API.
- `errly-backend/src/main/java/io/errly/backend/infrastructure/llm/OpenAiLlmService.java`
  Concrete provider-backed `LlmServicePort` implementation using `gpt-5.4-mini`.
- `errly-backend/src/test/java/io/errly/backend/infrastructure/llm/ErrorAnalysisPromptFactoryTest.java`
  Verify prompt context truncation and field selection.
- `errly-backend/src/test/java/io/errly/backend/infrastructure/llm/ErrorAnalysisValidatorTest.java`
  Verify strict JSON parsing and validation rules.
- `errly-backend/src/test/java/io/errly/backend/infrastructure/llm/OpenAiLlmServiceTest.java`
  Verify provider call formatting, skip/failure behavior, and parsed structured result.

### Optional Create If Template Coverage Is Missing

- `errly-backend/src/test/java/io/errly/backend/controllers/ErrorDetailControllerTest.java`
  Only if the existing MVC tests do not already cover detail rendering enough to protect the new analysis sections.

## Task 1: Add the structured analysis domain contract

**Files:**
- Create: `errly-backend/src/main/java/io/errly/backend/domain/ErrorAnalysisStatus.java`
- Create: `errly-backend/src/main/java/io/errly/backend/domain/ErrorAnalysisResult.java`
- Modify: `errly-backend/src/main/java/io/errly/backend/domain/ErrorDocument.java`
- Modify: `errly-backend/src/main/java/io/errly/backend/domain/port/LlmServicePort.java`
- Test: `errly-backend/src/test/java/io/errly/backend/application/usecase/ingestion/IngestErrorUseCaseTest.java`

- [ ] **Step 1: Write the failing tests for structured analysis persistence**

```java
@Test
void createsNewErrorDocumentWithStructuredAnalysisFields() {
    when(errorRepo.findByProjectIdAndTopClassAndTopMethodAndTopLine(any(), any(), any(), anyInt()))
            .thenReturn(Optional.empty());
    when(llmService.analyze(any())).thenReturn(ErrorAnalysisResult.completed(
            "Null dereference while saving user",
            "The service dereferences a null dependency or request field before validation.",
            List.of("A repository bean may be null", "The incoming payload may be missing a required field"),
            List.of("Top frame is Foo.bar line 10", "Exception type is NullPointerException"),
            List.of("Add a null guard around the object used on line 10", "Log the payload field used before dereference"),
            List.of("Validate the request before calling Foo.bar"),
            "medium",
            "gpt-5.4-mini",
            Instant.parse("2026-04-16T10:15:30Z")
    ));

    var output = useCase.execute(new IngestErrorUseCase.Input("proj1", "user1", Plan.PRO, basicPayload()));

    assertThat(output.document().getAnalysisStatus()).isEqualTo(ErrorAnalysisStatus.COMPLETED);
    assertThat(output.document().getAnalysisSummary()).isEqualTo("Null dereference while saving user");
    assertThat(output.document().getAnalysisProbableRootCause()).contains("null");
    assertThat(output.document().getAnalysisAlternativeHypotheses()).hasSize(2);
    assertThat(output.document().getAnalysisObservedEvidence()).contains("Top frame is Foo.bar line 10");
    assertThat(output.document().getAnalysisValidationSteps()).contains("Add a null guard around the object used on line 10");
    assertThat(output.document().getAnalysisSuggestedFix()).contains("Validate the request");
    assertThat(output.document().getAnalysisConfidence()).isEqualTo("medium");
    assertThat(output.document().getAnalysisModel()).isEqualTo("gpt-5.4-mini");
    assertThat(output.document().getAnalysisGeneratedAt()).isEqualTo(Instant.parse("2026-04-16T10:15:30Z"));
}

@Test
void marksAnalysisAsFailedWhenProviderThrows() {
    when(errorRepo.findByProjectIdAndTopClassAndTopMethodAndTopLine(any(), any(), any(), anyInt()))
            .thenReturn(Optional.empty());
    when(llmService.analyze(any())).thenThrow(new RuntimeException("provider timeout"));

    var output = useCase.execute(new IngestErrorUseCase.Input("proj1", "user1", Plan.PRO, basicPayload()));

    assertThat(output.document().getAnalysisStatus()).isEqualTo(ErrorAnalysisStatus.FAILED);
    assertThat(output.document().getAnalysisSummary()).isNull();
    verify(errorRepo, times(2)).save(any());
}
```

- [ ] **Step 2: Run the focused use case test and verify it fails**

Run: `bash -lc "export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64 && export PATH=\"$JAVA_HOME/bin:$PATH\" && mvn -q -Dtest=IngestErrorUseCaseTest test"`

Expected: FAIL because `ErrorDocument` and `LlmServicePort` do not yet expose structured analysis fields.

- [ ] **Step 3: Add the new domain types**

```java
package io.errly.backend.domain;

public enum ErrorAnalysisStatus {
    COMPLETED,
    FAILED,
    SKIPPED
}
```

```java
package io.errly.backend.domain;

import java.time.Instant;
import java.util.List;

public record ErrorAnalysisResult(
        ErrorAnalysisStatus status,
        String summary,
        String probableRootCause,
        List<String> alternativeHypotheses,
        List<String> observedEvidence,
        List<String> validationSteps,
        List<String> suggestedFix,
        String confidence,
        String model,
        Instant generatedAt
) {
    public static ErrorAnalysisResult completed(
            String summary,
            String probableRootCause,
            List<String> alternativeHypotheses,
            List<String> observedEvidence,
            List<String> validationSteps,
            List<String> suggestedFix,
            String confidence,
            String model,
            Instant generatedAt
    ) {
        return new ErrorAnalysisResult(
                ErrorAnalysisStatus.COMPLETED,
                summary,
                probableRootCause,
                alternativeHypotheses,
                observedEvidence,
                validationSteps,
                suggestedFix,
                confidence,
                model,
                generatedAt
        );
    }

    public static ErrorAnalysisResult failed() {
        return new ErrorAnalysisResult(ErrorAnalysisStatus.FAILED, null, null, List.of(), List.of(), List.of(), List.of(), null, null, null);
    }

    public static ErrorAnalysisResult skipped() {
        return new ErrorAnalysisResult(ErrorAnalysisStatus.SKIPPED, null, null, List.of(), List.of(), List.of(), List.of(), null, null, null);
    }
}
```

- [ ] **Step 4: Extend `ErrorDocument` and `LlmServicePort` with the structured contract**

```java
private ErrorAnalysisStatus analysisStatus;
private String analysisSummary;
private String analysisProbableRootCause;
private List<String> analysisAlternativeHypotheses = new ArrayList<>();
private List<String> analysisObservedEvidence = new ArrayList<>();
private List<String> analysisValidationSteps = new ArrayList<>();
private List<String> analysisSuggestedFix = new ArrayList<>();
private String analysisConfidence;
private String analysisModel;
private Instant analysisGeneratedAt;
```

```java
public interface LlmServicePort {
    ErrorAnalysisResult analyze(ErrorDocument error);
    default String analyzeBodyPattern(List<String> bodies) { return null; }
}
```

- [ ] **Step 5: Update `IngestErrorUseCaseTest` setup for the new port signature**

```java
when(llmService.analyze(any())).thenReturn(ErrorAnalysisResult.completed(
        "analysis summary",
        "probable root cause",
        List.of("alt hypothesis"),
        List.of("observed evidence"),
        List.of("validation step"),
        List.of("suggested fix"),
        "medium",
        "stub-model",
        Instant.parse("2026-04-16T00:00:00Z")
));
```

- [ ] **Step 6: Run the focused use case test and verify it now passes**

Run: `bash -lc "export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64 && export PATH=\"$JAVA_HOME/bin:$PATH\" && mvn -q -Dtest=IngestErrorUseCaseTest test"`

Expected: PASS

- [ ] **Step 7: Commit**

```bash
git add errly-backend/src/main/java/io/errly/backend/domain/ErrorAnalysisStatus.java \
        errly-backend/src/main/java/io/errly/backend/domain/ErrorAnalysisResult.java \
        errly-backend/src/main/java/io/errly/backend/domain/ErrorDocument.java \
        errly-backend/src/main/java/io/errly/backend/domain/port/LlmServicePort.java \
        errly-backend/src/test/java/io/errly/backend/application/usecase/ingestion/IngestErrorUseCaseTest.java
git commit -m "add structured error analysis contract"
```

## Task 2: Add LLM configuration and prompt/validation helpers

**Files:**
- Create: `errly-backend/src/main/java/io/errly/backend/infrastructure/llm/LlmProperties.java`
- Create: `errly-backend/src/main/java/io/errly/backend/infrastructure/llm/ErrorAnalysisPromptFactory.java`
- Create: `errly-backend/src/main/java/io/errly/backend/infrastructure/llm/ErrorAnalysisValidator.java`
- Modify: `errly-backend/src/main/resources/application.yml`
- Test: `errly-backend/src/test/java/io/errly/backend/infrastructure/llm/ErrorAnalysisPromptFactoryTest.java`
- Test: `errly-backend/src/test/java/io/errly/backend/infrastructure/llm/ErrorAnalysisValidatorTest.java`

- [ ] **Step 1: Write the failing tests for prompt construction and JSON validation**

```java
@Test
void promptFactoryBuildsEnglishInstructionsAndTruncatesStacktrace() {
    ErrorDocument error = new ErrorDocument();
    error.setExceptionClass("java.lang.NullPointerException");
    error.setMessage("null");
    error.setTopClass("Foo");
    error.setTopMethod("bar");
    error.setTopLine(10);
    error.setStacktrace("x".repeat(20_000));
    error.setRequest(Map.of("endpoint", "/users", "method", "POST"));

    LlmProperties properties = new LlmProperties(true, "openai", "gpt-5.4-mini", "https://api.openai.com/v1", "test-key", 4000, 3000);
    ErrorAnalysisPromptFactory factory = new ErrorAnalysisPromptFactory(properties);

    String prompt = factory.build(error);

    assertThat(prompt).contains("always respond in English");
    assertThat(prompt).contains("\"exceptionClass\":\"java.lang.NullPointerException\"");
    assertThat(prompt.length()).isLessThan(8_000);
}

@Test
void validatorRejectsMissingRequiredFields() {
    String json = """
        {"summary":"x","probableRootCause":"y","confidence":"medium"}
        """;

    ErrorAnalysisValidator validator = new ErrorAnalysisValidator(new ObjectMapper());

    assertThatThrownBy(() -> validator.parse(json))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("alternativeHypotheses");
}
```

- [ ] **Step 2: Run the helper tests and verify they fail**

Run: `bash -lc "export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64 && export PATH=\"$JAVA_HOME/bin:$PATH\" && mvn -q -Dtest=ErrorAnalysisPromptFactoryTest,ErrorAnalysisValidatorTest test"`

Expected: FAIL because the helper classes do not exist yet.

- [ ] **Step 3: Add configuration properties and prompt factory**

```java
@ConfigurationProperties(prefix = "errly.llm")
public record LlmProperties(
        boolean enabled,
        String provider,
        String model,
        String baseUrl,
        String apiKey,
        int timeoutMillis,
        int maxInputChars
) {}
```

```java
public class ErrorAnalysisPromptFactory {

    private final LlmProperties properties;

    public ErrorAnalysisPromptFactory(LlmProperties properties) {
        this.properties = properties;
    }

    public String build(ErrorDocument error) {
        String stacktrace = truncate(error.getStacktrace(), properties.maxInputChars());
        Map<String, Object> context = Map.of(
                "exceptionClass", safe(error.getExceptionClass()),
                "message", safe(error.getMessage()),
                "topClass", safe(error.getTopClass()),
                "topMethod", safe(error.getTopMethod()),
                "topLine", error.getTopLine(),
                "stacktrace", stacktrace,
                "request", error.getRequest() == null ? Map.of() : error.getRequest(),
                "jvm", error.getJvm() == null ? Map.of() : error.getJvm(),
                "outboundBodies", error.getOutboundRequestBodies(),
                "inboundBodies", error.getInboundRequestBodies()
        );
        return """
                You are diagnosing a backend production error for a developer.
                Always respond in English.
                Use only the provided evidence.
                Do not invent logs, code, database state, configs, or runtime facts.
                Return strict JSON with keys:
                summary, probableRootCause, alternativeHypotheses, observedEvidence, validationSteps, suggestedFix, confidence.

                Evidence:
                """ + new ObjectMapper().writeValueAsString(context);
    }
}
```

- [ ] **Step 4: Add strict validation/parsing**

```java
public class ErrorAnalysisValidator {

    private final ObjectMapper objectMapper;

    public ErrorAnalysisValidator(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public ErrorAnalysisResult parse(String json) {
        JsonNode root = read(json);
        requireText(root, "summary");
        requireText(root, "probableRootCause");
        requireArray(root, "alternativeHypotheses");
        requireArray(root, "observedEvidence");
        requireArray(root, "validationSteps");
        requireArray(root, "suggestedFix");
        requireConfidence(root.path("confidence").asText());

        return ErrorAnalysisResult.completed(
                root.path("summary").asText(),
                root.path("probableRootCause").asText(),
                toStrings(root.path("alternativeHypotheses")),
                toStrings(root.path("observedEvidence")),
                toStrings(root.path("validationSteps")),
                toStrings(root.path("suggestedFix")),
                root.path("confidence").asText(),
                null,
                null
        );
    }
}
```

- [ ] **Step 5: Add default application properties**

```yaml
errly:
  llm:
    enabled: ${ERRLY_LLM_ENABLED:false}
    provider: ${ERRLY_LLM_PROVIDER:openai}
    model: ${ERRLY_LLM_MODEL:gpt-5.4-mini}
    base-url: ${ERRLY_LLM_BASE_URL:https://api.openai.com/v1}
    api-key: ${OPENAI_API_KEY:}
    timeout-millis: ${ERRLY_LLM_TIMEOUT_MILLIS:4000}
    max-input-chars: ${ERRLY_LLM_MAX_INPUT_CHARS:12000}
```

- [ ] **Step 6: Run the helper tests and verify they pass**

Run: `bash -lc "export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64 && export PATH=\"$JAVA_HOME/bin:$PATH\" && mvn -q -Dtest=ErrorAnalysisPromptFactoryTest,ErrorAnalysisValidatorTest test"`

Expected: PASS

- [ ] **Step 7: Commit**

```bash
git add errly-backend/src/main/java/io/errly/backend/infrastructure/llm/LlmProperties.java \
        errly-backend/src/main/java/io/errly/backend/infrastructure/llm/ErrorAnalysisPromptFactory.java \
        errly-backend/src/main/java/io/errly/backend/infrastructure/llm/ErrorAnalysisValidator.java \
        errly-backend/src/main/resources/application.yml \
        errly-backend/src/test/java/io/errly/backend/infrastructure/llm/ErrorAnalysisPromptFactoryTest.java \
        errly-backend/src/test/java/io/errly/backend/infrastructure/llm/ErrorAnalysisValidatorTest.java
git commit -m "add llm prompt and validation helpers"
```

## Task 3: Implement the OpenAI-backed provider behind the port

**Files:**
- Create: `errly-backend/src/main/java/io/errly/backend/infrastructure/llm/OpenAiResponsesClient.java`
- Create: `errly-backend/src/main/java/io/errly/backend/infrastructure/llm/OpenAiLlmService.java`
- Modify: `errly-backend/src/main/java/io/errly/backend/infrastructure/llm/StubLlmService.java`
- Modify: `errly-backend/src/main/java/io/errly/backend/config/ErrlyBackendConfig.java`
- Test: `errly-backend/src/test/java/io/errly/backend/infrastructure/llm/OpenAiLlmServiceTest.java`

- [ ] **Step 1: Write the failing provider tests**

```java
@Test
void returnsSkippedWhenFeatureDisabled() {
    LlmProperties properties = new LlmProperties(false, "openai", "gpt-5.4-mini", "https://api.openai.com/v1", "", 4000, 12000);
    OpenAiLlmService service = new OpenAiLlmService(properties, client, promptFactory, validator);

    ErrorAnalysisResult result = service.analyze(new ErrorDocument());

    assertThat(result.status()).isEqualTo(ErrorAnalysisStatus.SKIPPED);
    verifyNoInteractions(client);
}

@Test
void returnsCompletedResultWhenOpenAiReturnsValidJson() {
    when(promptFactory.build(any())).thenReturn("prompt");
    when(client.createResponse(any())).thenReturn("""
        {"summary":"Summary","probableRootCause":"Cause","alternativeHypotheses":["A"],"observedEvidence":["B"],"validationSteps":["C"],"suggestedFix":["D"],"confidence":"high"}
        """);

    ErrorAnalysisResult result = service.analyze(new ErrorDocument());

    assertThat(result.status()).isEqualTo(ErrorAnalysisStatus.COMPLETED);
    assertThat(result.model()).isEqualTo("gpt-5.4-mini");
}
```

- [ ] **Step 2: Run the provider tests and verify they fail**

Run: `bash -lc "export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64 && export PATH=\"$JAVA_HOME/bin:$PATH\" && mvn -q -Dtest=OpenAiLlmServiceTest test"`

Expected: FAIL because the OpenAI client and service do not exist yet.

- [ ] **Step 3: Add the OpenAI HTTP client**

```java
public class OpenAiResponsesClient {

    private final RestTemplate restTemplate;
    private final LlmProperties properties;

    public OpenAiResponsesClient(RestTemplate restTemplate, LlmProperties properties) {
        this.restTemplate = restTemplate;
        this.properties = properties;
    }

    public String createResponse(String prompt) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(properties.apiKey());
        headers.setContentType(MediaType.APPLICATION_JSON);

        Map<String, Object> body = Map.of(
                "model", properties.model(),
                "input", prompt,
                "text", Map.of(
                        "format", Map.of(
                                "type", "json_schema",
                                "name", "error_analysis",
                                "schema", Map.of(
                                        "type", "object",
                                        "additionalProperties", false,
                                        "required", List.of("summary", "probableRootCause", "alternativeHypotheses", "observedEvidence", "validationSteps", "suggestedFix", "confidence")
                                )
                        )
                )
        );

        ResponseEntity<JsonNode> response = restTemplate.exchange(
                properties.baseUrl() + "/responses",
                HttpMethod.POST,
                new HttpEntity<>(body, headers),
                JsonNode.class
        );

        return response.getBody().path("output").get(0).path("content").get(0).path("text").asText();
    }
}
```

- [ ] **Step 4: Add the provider-backed service and safe stub behavior**

```java
@Service("realLlmService")
@ConditionalOnProperty(prefix = "errly.llm", name = "enabled", havingValue = "true")
public class OpenAiLlmService implements LlmServicePort {

    private final LlmProperties properties;
    private final OpenAiResponsesClient client;
    private final ErrorAnalysisPromptFactory promptFactory;
    private final ErrorAnalysisValidator validator;

    @Override
    public ErrorAnalysisResult analyze(ErrorDocument error) {
        if (!properties.enabled() || properties.apiKey() == null || properties.apiKey().isBlank()) {
            return ErrorAnalysisResult.skipped();
        }
        try {
            String response = client.createResponse(promptFactory.build(error));
            ErrorAnalysisResult parsed = validator.parse(response);
            return new ErrorAnalysisResult(
                    parsed.status(),
                    parsed.summary(),
                    parsed.probableRootCause(),
                    parsed.alternativeHypotheses(),
                    parsed.observedEvidence(),
                    parsed.validationSteps(),
                    parsed.suggestedFix(),
                    parsed.confidence(),
                    properties.model(),
                    Instant.now()
            );
        } catch (Exception ex) {
            return ErrorAnalysisResult.failed();
        }
    }
}
```

```java
@Service
@ConditionalOnMissingBean(name = "realLlmService")
public class StubLlmService implements LlmServicePort {
    @Override
    public ErrorAnalysisResult analyze(ErrorDocument error) {
        return ErrorAnalysisResult.skipped();
    }
}
```

- [ ] **Step 5: Wire configuration beans**

```java
@Bean
@ConfigurationProperties(prefix = "errly.llm")
public LlmProperties llmProperties() {
    return new LlmProperties(false, "openai", "gpt-5.4-mini", "https://api.openai.com/v1", "", 4000, 12000);
}

@Bean
public OpenAiResponsesClient openAiResponsesClient(RestTemplate restTemplate, LlmProperties llmProperties) {
    return new OpenAiResponsesClient(restTemplate, llmProperties);
}
```

- [ ] **Step 6: Run the provider tests and verify they pass**

Run: `bash -lc "export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64 && export PATH=\"$JAVA_HOME/bin:$PATH\" && mvn -q -Dtest=OpenAiLlmServiceTest test"`

Expected: PASS

- [ ] **Step 7: Commit**

```bash
git add errly-backend/src/main/java/io/errly/backend/infrastructure/llm/OpenAiResponsesClient.java \
        errly-backend/src/main/java/io/errly/backend/infrastructure/llm/OpenAiLlmService.java \
        errly-backend/src/main/java/io/errly/backend/infrastructure/llm/StubLlmService.java \
        errly-backend/src/main/java/io/errly/backend/config/ErrlyBackendConfig.java \
        errly-backend/src/test/java/io/errly/backend/infrastructure/llm/OpenAiLlmServiceTest.java
git commit -m "add openai-backed llm provider"
```

## Task 4: Integrate structured analysis into ingestion

**Files:**
- Modify: `errly-backend/src/main/java/io/errly/backend/application/usecase/ingestion/IngestErrorUseCase.java`
- Modify: `errly-backend/src/test/java/io/errly/backend/application/usecase/ingestion/IngestErrorUseCaseTest.java`

- [ ] **Step 1: Write the failing ingestion tests for skip/failure semantics**

```java
@Test
void marksAnalysisAsSkippedWhenProviderReturnsSkipped() {
    when(errorRepo.findByProjectIdAndTopClassAndTopMethodAndTopLine(any(), any(), any(), anyInt()))
            .thenReturn(Optional.empty());
    when(llmService.analyze(any())).thenReturn(ErrorAnalysisResult.skipped());

    var output = useCase.execute(new IngestErrorUseCase.Input("proj1", "user1", Plan.FREE, basicPayload()));

    assertThat(output.document().getAnalysisStatus()).isEqualTo(ErrorAnalysisStatus.SKIPPED);
    assertThat(output.document().getAnalysisSummary()).isNull();
}

@Test
void doesNotReanalyzeExistingErrors() {
    ErrorDocument existing = new ErrorDocument();
    existing.setProjectId("proj1");
    existing.setTopClass("Foo");
    existing.setTopMethod("bar");
    existing.setTopLine(10);
    existing.setCount(1);
    existing.setRecentHits(1);
    existing.setRecentWindowStart(Instant.now());
    existing.setLastSeenAt(Instant.now());
    when(errorRepo.findByProjectIdAndTopClassAndTopMethodAndTopLine("proj1", "Foo", "bar", 10))
            .thenReturn(Optional.of(existing));

    useCase.execute(new IngestErrorUseCase.Input("proj1", "user1", Plan.PRO, basicPayload()));

    verify(llmService, never()).analyze(existing);
}
```

- [ ] **Step 2: Run the ingestion tests and verify they fail**

Run: `bash -lc "export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64 && export PATH=\"$JAVA_HOME/bin:$PATH\" && mvn -q -Dtest=IngestErrorUseCaseTest test"`

Expected: FAIL because `IngestErrorUseCase` still writes the legacy free-text field only.

- [ ] **Step 3: Implement the structured analysis save path**

```java
ErrorDocument saved = errorRepo.save(doc);
log.debug("INGEST new error saved: docId={} class={}", saved.getId(), saved.getExceptionClass());

ErrorAnalysisResult analysisResult;
try {
    analysisResult = llmService.analyze(saved);
} catch (Exception ex) {
    log.warn("INGEST analysis failed: docId={} message={}", saved.getId(), ex.getMessage());
    analysisResult = ErrorAnalysisResult.failed();
}

applyAnalysis(saved, analysisResult);
ErrorDocument finalSaved = errorRepo.save(saved);
```

```java
private void applyAnalysis(ErrorDocument document, ErrorAnalysisResult result) {
    document.setAnalysisStatus(result.status());
    document.setAnalysisSummary(result.summary());
    document.setAnalysisProbableRootCause(result.probableRootCause());
    document.setAnalysisAlternativeHypotheses(new ArrayList<>(result.alternativeHypotheses()));
    document.setAnalysisObservedEvidence(new ArrayList<>(result.observedEvidence()));
    document.setAnalysisValidationSteps(new ArrayList<>(result.validationSteps()));
    document.setAnalysisSuggestedFix(new ArrayList<>(result.suggestedFix()));
    document.setAnalysisConfidence(result.confidence());
    document.setAnalysisModel(result.model());
    document.setAnalysisGeneratedAt(result.generatedAt());
}
```

- [ ] **Step 4: Remove reliance on legacy `analysis` assertions in tests**

```java
assertThat(doc.getAnalysis()).isNull();
assertThat(doc.getAnalysisSummary()).isEqualTo("analysis summary");
assertThat(doc.getAnalysisStatus()).isEqualTo(ErrorAnalysisStatus.COMPLETED);
```

- [ ] **Step 5: Run the ingestion tests and verify they pass**

Run: `bash -lc "export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64 && export PATH=\"$JAVA_HOME/bin:$PATH\" && mvn -q -Dtest=IngestErrorUseCaseTest test"`

Expected: PASS

- [ ] **Step 6: Commit**

```bash
git add errly-backend/src/main/java/io/errly/backend/application/usecase/ingestion/IngestErrorUseCase.java \
        errly-backend/src/test/java/io/errly/backend/application/usecase/ingestion/IngestErrorUseCaseTest.java
git commit -m "persist structured llm analysis on ingestion"
```

## Task 5: Render structured analysis on the error detail page

**Files:**
- Modify: `errly-backend/src/main/resources/templates/error-detail.html`
- Modify: `errly-backend/src/test/java/io/errly/backend/controllers/TrackedMethodDetailControllerTest.java`
- Optional Test: `errly-backend/src/test/java/io/errly/backend/controllers/ErrorDetailControllerTest.java`

- [ ] **Step 1: Write the failing MVC/template assertion**

```java
@Test
void errorDetailRendersStructuredAnalysisSections() throws Exception {
    ErrorDocument error = new ErrorDocument();
    error.setProjectId("proj-1");
    error.setAnalysisStatus(ErrorAnalysisStatus.COMPLETED);
    error.setAnalysisSummary("Summary text");
    error.setAnalysisProbableRootCause("Root cause text");
    error.setAnalysisAlternativeHypotheses(List.of("Hypothesis A"));
    error.setAnalysisObservedEvidence(List.of("Evidence A"));
    error.setAnalysisValidationSteps(List.of("Validation A"));
    error.setAnalysisSuggestedFix(List.of("Fix A"));
    error.setAnalysisConfidence("medium");

    when(getErrorDetailUseCase.execute(any()))
            .thenReturn(new GetErrorDetailUseCase.Output(error));

    mockMvc.perform(get("/errors/err-1"))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("Probable root cause")))
            .andExpect(content().string(containsString("Hypothesis A")))
            .andExpect(content().string(containsString("Validation A")))
            .andExpect(content().string(containsString("Confidence")));
}
```

- [ ] **Step 2: Run the relevant MVC test and verify it fails**

Run: `bash -lc "export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64 && export PATH=\"$JAVA_HOME/bin:$PATH\" && mvn -q -Dtest=TrackedMethodDetailControllerTest,ErrorActionControllerTest test"`

Expected: FAIL or remain uncovered until a dedicated error-detail controller test is added.

- [ ] **Step 3: Replace the free-text block with sectioned rendering**

```html
<div class="card" th:if="${error.analysisStatus != null and error.analysisStatus.name() == 'COMPLETED'}">
    <p class="section-label">AI analysis</p>

    <div class="analysis-section" th:if="${error.analysisSummary != null}">
        <p class="bodies-label">Summary</p>
        <div class="analysis-box" th:text="${error.analysisSummary}"></div>
    </div>

    <div class="analysis-section" th:if="${error.analysisProbableRootCause != null}">
        <p class="bodies-label">Probable root cause</p>
        <div class="analysis-box" th:text="${error.analysisProbableRootCause}"></div>
    </div>

    <div class="analysis-section" th:if="${!#lists.isEmpty(error.analysisAlternativeHypotheses)}">
        <p class="bodies-label">Alternative hypotheses</p>
        <ul class="analysis-list">
            <li th:each="item : ${error.analysisAlternativeHypotheses}" th:text="${item}"></li>
        </ul>
    </div>
</div>

<div class="card" th:if="${error.analysisStatus != null and error.analysisStatus.name() != 'COMPLETED'}">
    <p class="section-label">AI analysis</p>
    <div class="analysis-box">Analysis unavailable.</div>
</div>
```

- [ ] **Step 4: Add matching sections for evidence, validation, suggested fix, and confidence**

```html
<div class="analysis-section" th:if="${!#lists.isEmpty(error.analysisObservedEvidence)}">
    <p class="bodies-label">Observed evidence</p>
    <ul class="analysis-list">
        <li th:each="item : ${error.analysisObservedEvidence}" th:text="${item}"></li>
    </ul>
</div>
<div class="analysis-section" th:if="${!#lists.isEmpty(error.analysisValidationSteps)}">
    <p class="bodies-label">How to validate</p>
    <ul class="analysis-list">
        <li th:each="item : ${error.analysisValidationSteps}" th:text="${item}"></li>
    </ul>
</div>
<div class="analysis-section" th:if="${!#lists.isEmpty(error.analysisSuggestedFix)}">
    <p class="bodies-label">Suggested fix</p>
    <ul class="analysis-list">
        <li th:each="item : ${error.analysisSuggestedFix}" th:text="${item}"></li>
    </ul>
</div>
<div class="analysis-section" th:if="${error.analysisConfidence != null}">
    <p class="bodies-label">Confidence</p>
    <div class="analysis-box" th:text="${error.analysisConfidence}"></div>
</div>
```

- [ ] **Step 5: Run the MVC test and verify it passes**

Run: `bash -lc "export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64 && export PATH=\"$JAVA_HOME/bin:$PATH\" && mvn -q -Dtest=TrackedMethodDetailControllerTest,ErrorActionControllerTest test"`

Expected: PASS if the detail rendering is covered there; otherwise PASS with the dedicated error-detail controller test added in this task.

- [ ] **Step 6: Commit**

```bash
git add errly-backend/src/main/resources/templates/error-detail.html \
        errly-backend/src/test/java/io/errly/backend/controllers/TrackedMethodDetailControllerTest.java
git commit -m "render structured ai analysis on error detail"
```

## Task 6: Run final verification and keep the spec/plan in sync

**Files:**
- Modify if needed: `docs/superpowers/specs/2026-04-16-error-analysis-llm-design.md`
- Modify if needed: `docs/superpowers/plans/2026-04-16-error-analysis-llm.md`

- [ ] **Step 1: Run the targeted backend verification suite**

Run: `bash -lc "export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64 && export PATH=\"$JAVA_HOME/bin:$PATH\" && mvn -q -Dtest=IngestErrorUseCaseTest,ErrorAnalysisPromptFactoryTest,ErrorAnalysisValidatorTest,OpenAiLlmServiceTest,TrackedMethodDetailControllerTest,ErrorActionControllerTest test"`

Expected: PASS

- [ ] **Step 2: Run one broader safety check for the backend module**

Run: `bash -lc "export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64 && export PATH=\"$JAVA_HOME/bin:$PATH\" && mvn -q test"`

Expected: PASS

- [ ] **Step 3: If test names or files changed during implementation, update this plan inline**

```md
- Replace any stale test command with the exact class names used in the final code.
- Replace any file path that moved during implementation.
```

- [ ] **Step 4: Commit the finished feature**

```bash
git add errly-backend/pom.xml \
        errly-backend/src/main/resources/application.yml \
        errly-backend/src/main/java/io/errly/backend/domain \
        errly-backend/src/main/java/io/errly/backend/infrastructure/llm \
        errly-backend/src/main/java/io/errly/backend/application/usecase/ingestion/IngestErrorUseCase.java \
        errly-backend/src/main/resources/templates/error-detail.html \
        errly-backend/src/test/java/io/errly/backend/application/usecase/ingestion/IngestErrorUseCaseTest.java \
        errly-backend/src/test/java/io/errly/backend/infrastructure/llm \
        errly-backend/src/test/java/io/errly/backend/controllers
git commit -m "add structured llm error analysis"
```

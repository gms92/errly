# Client Input Error Analysis Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace the AI investigation-prompt card only for `Client Input Error` with a category-specific `Likely cause` / `Next check` experience, while preserving current AI behavior for every other category.

**Architecture:** Keep the current analysis pipeline intact for non-client-input categories and add a narrow category-gated branch for client-input output. Extend the LLM result contract, persist the extra fields on `ErrorDocument`, and switch rendering based on `analysisCategory == Client Input Error` without changing the existing dashboard/detail layout structure.

**Tech Stack:** Spring Boot MVC, Thymeleaf, Mongo document model, OpenAI Responses API integration, JUnit 5, Mockito, AssertJ.

---

## File Map

### Existing files to modify

- `src/main/java/io/errly/backend/domain/ErrorDocument.java`
  Stores analysis fields persisted to Mongo and read by dashboard/detail/email renderers.
- `src/main/java/io/errly/backend/domain/ErrorAnalysisResult.java`
  Carries the structured LLM output through the ingestion pipeline.
- `src/main/java/io/errly/backend/application/usecase/ingestion/IngestErrorUseCase.java`
  Applies `ErrorAnalysisResult` to `ErrorDocument`.
- `src/main/java/io/errly/backend/infrastructure/llm/ErrorAnalysisPromptFactory.java`
  Builds the category-aware LLM instructions and prompt context.
- `src/main/java/io/errly/backend/infrastructure/llm/ErrorAnalysisValidator.java`
  Parses and validates the strict JSON returned by the LLM.
- `src/main/java/io/errly/backend/controllers/DashboardController.java`
  Adds template attributes used by the error detail screen.
- `src/main/resources/templates/error-detail.html`
  Renders the analysis section on the detail page.
- `src/main/resources/templates/dashboard.html`
  Renders the inline AI analysis block in the dashboard error cards.
- `src/main/resources/templates/email/alert.html`
  Renders the analysis block for new-error alert emails.
- `src/main/resources/templates/email/resolved-returned.html`
  Renders the analysis block for resolved-returned emails.

### Existing tests to modify

- `src/test/java/io/errly/backend/application/usecase/ingestion/IngestErrorUseCaseTest.java`
- `src/test/java/io/errly/backend/controllers/ErrorDetailControllerTest.java`
- `src/test/java/io/errly/backend/controllers/DashboardBannerTest.java`
- `src/test/java/io/errly/backend/infrastructure/llm/ErrorAnalysisPromptFactoryTest.java`
- `src/test/java/io/errly/backend/infrastructure/llm/ErrorAnalysisValidatorTest.java`
- `src/test/java/io/errly/backend/infrastructure/llm/OpenAiLlmServiceTest.java`
- `src/test/java/io/errly/backend/infrastructure/llm/OpenAiResponsesClientTest.java`
- `src/test/java/io/errly/backend/infrastructure/slack/SlackNotificationServiceTest.java`
- `src/test/java/io/errly/backend/infrastructure/discord/DiscordNotificationServiceTest.java`

### New tests likely to create

- None required if current test files are extended in place. Prefer adding focused test cases to existing suites instead of creating new files.

---

### Task 1: Extend The Analysis Result Contract

**Files:**
- Modify: `src/main/java/io/errly/backend/domain/ErrorDocument.java`
- Modify: `src/main/java/io/errly/backend/domain/ErrorAnalysisResult.java`
- Modify: `src/main/java/io/errly/backend/application/usecase/ingestion/IngestErrorUseCase.java`
- Test: `src/test/java/io/errly/backend/application/usecase/ingestion/IngestErrorUseCaseTest.java`

- [ ] **Step 1: Write the failing ingestion test for persisted client-input guidance**

Add a test to `IngestErrorUseCaseTest` that proves the use case persists the new client-input fields when the LLM returns `Client Input Error`.

```java
@Test
void persistsClientInputAnalysisFieldsWhenAnalysisCategoryIsClientInputError() {
    when(errorRepo.findByProjectIdAndTopClassAndTopMethodAndTopLine(any(), any(), any(), anyInt()))
            .thenReturn(Optional.empty());
    when(llmService.analyze(any())).thenReturn(ErrorAnalysisResult.completed(
            "Client Input Error",
            "The request appears to contain invalid client input that the API rejected during validation.",
            null,
            "The payload likely violates a required field or format expected by this endpoint.",
            "Review the request contract for the endpoint, confirm required fields and formats, and verify the 4xx response clearly explains the invalid input.",
            "gpt-5.4-mini",
            Instant.parse("2026-05-27T12:00:00Z")
    ));

    IngestErrorUseCase.Output output = useCase.execute(
            new IngestErrorUseCase.Input("proj1", "user1", Plan.PRO, basicPayload()));

    ErrorDocument doc = output.document();
    assertThat(doc.getAnalysisCategory()).isEqualTo("Client Input Error");
    assertThat(doc.getAnalysisExplanation()).contains("invalid client input");
    assertThat(doc.getAnalysisInvestigationPrompt()).isNull();
    assertThat(doc.getClientInputLikelyCause()).contains("required field or format");
    assertThat(doc.getClientInputNextCheck()).contains("request contract");
}
```

- [ ] **Step 2: Run the ingestion test to verify it fails**

Run:

```bash
/bin/bash -lc 'export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64 && export PATH="$JAVA_HOME/bin:$PATH" && mvn -q -Dtest=IngestErrorUseCaseTest test'
```

Expected: FAIL because `ErrorAnalysisResult.completed(...)` does not yet accept the client-input-specific fields and/or `ErrorDocument` has no getters for them.

- [ ] **Step 3: Extend the domain objects with client-input-specific analysis fields**

Update `ErrorAnalysisResult` and `ErrorDocument` to carry the new data without changing behavior for other categories.

```java
public record ErrorAnalysisResult(
        ErrorAnalysisStatus status,
        String category,
        String explanation,
        String investigationPrompt,
        String clientInputLikelyCause,
        String clientInputNextCheck,
        String model,
        Instant generatedAt
) {
    public static ErrorAnalysisResult completed(
            String category,
            String explanation,
            String investigationPrompt,
            String clientInputLikelyCause,
            String clientInputNextCheck,
            String model,
            Instant generatedAt
    ) {
        return new ErrorAnalysisResult(
                ErrorAnalysisStatus.COMPLETED,
                category,
                explanation,
                investigationPrompt,
                clientInputLikelyCause,
                clientInputNextCheck,
                model,
                generatedAt
        );
    }
}
```

```java
private String clientInputLikelyCause;
private String clientInputNextCheck;

public String getClientInputLikelyCause() { return clientInputLikelyCause; }
public void setClientInputLikelyCause(String clientInputLikelyCause) { this.clientInputLikelyCause = clientInputLikelyCause; }
public String getClientInputNextCheck() { return clientInputNextCheck; }
public void setClientInputNextCheck(String clientInputNextCheck) { this.clientInputNextCheck = clientInputNextCheck; }
```

```java
private void applyAnalysis(ErrorDocument document, ErrorAnalysisResult analysis) {
    document.setAnalysisStatus(analysis.status());
    document.setAnalysisCategory(analysis.category());
    document.setAnalysisExplanation(analysis.explanation());
    document.setAnalysisInvestigationPrompt(analysis.investigationPrompt());
    document.setClientInputLikelyCause(analysis.clientInputLikelyCause());
    document.setClientInputNextCheck(analysis.clientInputNextCheck());
    document.setAnalysisModel(analysis.model());
    document.setAnalysisGeneratedAt(analysis.generatedAt());
}
```

- [ ] **Step 4: Run the ingestion test to verify it passes**

Run:

```bash
/bin/bash -lc 'export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64 && export PATH="$JAVA_HOME/bin:$PATH" && mvn -q -Dtest=IngestErrorUseCaseTest test'
```

Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add src/main/java/io/errly/backend/domain/ErrorDocument.java src/main/java/io/errly/backend/domain/ErrorAnalysisResult.java src/main/java/io/errly/backend/application/usecase/ingestion/IngestErrorUseCase.java src/test/java/io/errly/backend/application/usecase/ingestion/IngestErrorUseCaseTest.java
git commit -m "feat: persist client input analysis guidance"
```

---

### Task 2: Make The LLM Contract Category-Aware

**Files:**
- Modify: `src/main/java/io/errly/backend/infrastructure/llm/ErrorAnalysisPromptFactory.java`
- Modify: `src/main/java/io/errly/backend/infrastructure/llm/ErrorAnalysisValidator.java`
- Test: `src/test/java/io/errly/backend/infrastructure/llm/ErrorAnalysisPromptFactoryTest.java`
- Test: `src/test/java/io/errly/backend/infrastructure/llm/ErrorAnalysisValidatorTest.java`
- Test: `src/test/java/io/errly/backend/infrastructure/llm/OpenAiLlmServiceTest.java`
- Test: `src/test/java/io/errly/backend/infrastructure/llm/OpenAiResponsesClientTest.java`

- [ ] **Step 1: Write the failing LLM-contract tests**

Extend the validator, prompt-factory, client-schema, and service tests to describe the new `Client Input Error` path without changing the existing non-client-input assertions.

```java
@Test
void parseAcceptsClientInputErrorWithoutInvestigationPromptAndWithClientInputSections() {
    ErrorAnalysisResult result = validator.parse("""
            {
              "category": "Client Input Error",
              "explanation": "The request appears to contain invalid client input rejected during validation.",
              "clientInputLikelyCause": "A required field or format likely does not match the endpoint contract.",
              "clientInputNextCheck": "Review the endpoint contract, validation rules, and the 4xx response returned to the client."
            }
            """);

    assertThat(result.category()).isEqualTo("Client Input Error");
    assertThat(result.investigationPrompt()).isNull();
    assertThat(result.clientInputLikelyCause()).contains("endpoint contract");
    assertThat(result.clientInputNextCheck()).contains("4xx response");
}
```

```java
@Test
void buildAsksForClientInputSpecificFieldsWhenLikelyCategoryIsClientInputError() {
    ErrorDocument error = new ErrorDocument();
    error.setExceptionClass("org.springframework.web.bind.MethodArgumentNotValidException");
    error.setMessage("Validation failed");

    String prompt = factory.build(error);

    assertThat(prompt).contains("clientInputLikelyCause");
    assertThat(prompt).contains("clientInputNextCheck");
    assertThat(prompt).contains("do not invent exact invalid fields without evidence");
}
```

```java
@Test
void createResponseSendsSchemaWithClientInputFields() {
    // assert OpenAI schema properties now include:
    // category, explanation, investigationPrompt, clientInputLikelyCause, clientInputNextCheck
}
```

```java
@Test
void returnsCompletedResultWhenClientReturnsValidClientInputJson() {
    when(client.createResponse(any())).thenReturn("""
            {
              "category": "Client Input Error",
              "explanation": "The request appears to contain invalid client input rejected during validation.",
              "clientInputLikelyCause": "A required field or format likely does not match the endpoint contract.",
              "clientInputNextCheck": "Review the endpoint contract, validation rules, and the 4xx response returned to the client."
            }
            """);

    ErrorAnalysisResult result = service.analyze(sampleError());

    assertThat(result.category()).isEqualTo("Client Input Error");
    assertThat(result.investigationPrompt()).isNull();
    assertThat(result.clientInputLikelyCause()).isNotBlank();
    assertThat(result.clientInputNextCheck()).isNotBlank();
}
```

- [ ] **Step 2: Run the focused LLM tests to verify they fail**

Run:

```bash
/bin/bash -lc 'export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64 && export PATH="$JAVA_HOME/bin:$PATH" && mvn -q -Dtest=ErrorAnalysisPromptFactoryTest,ErrorAnalysisValidatorTest,OpenAiLlmServiceTest,OpenAiResponsesClientTest test'
```

Expected: FAIL because the prompt, schema, validator, and `ErrorAnalysisResult` contract still assume the old three-field output.

- [ ] **Step 3: Implement category-aware output without breaking other categories**

Update the prompt instructions to request all fields but define the category behavior clearly:

```java
return """
        You are diagnosing a backend production error for a developer.
        Always respond in English.
        Use only the provided evidence.
        Do not invent logs, code, database state, configuration, or runtime facts.
        Return strict JSON with exactly these keys:
        category, explanation, investigationPrompt, clientInputLikelyCause, clientInputNextCheck.
        category must be exactly one of:
        Client Input Error, Backend Bug, External Dependency Error, Configuration / Environment Error, Unknown / Needs Investigation.
        explanation must clearly state what the error is and why it happens based only on the provided evidence.
        For Client Input Error:
        - investigationPrompt must be an empty string
        - clientInputLikelyCause must briefly describe the likely invalid input pattern
        - clientInputNextCheck must briefly describe what to review next
        - do not invent exact invalid fields without evidence
        For every other category:
        - investigationPrompt must be a strong prompt the developer can copy into another LLM to investigate and fix the error
        - clientInputLikelyCause must be an empty string
        - clientInputNextCheck must be an empty string
        """;
```

Update validator parsing to accept empty-but-textual values and normalize blanks to `null`:

```java
String category = requireCategory(root, "category");
String explanation = requireText(root, "explanation");
String investigationPrompt = optionalText(root, "investigationPrompt");
String clientInputLikelyCause = optionalText(root, "clientInputLikelyCause");
String clientInputNextCheck = optionalText(root, "clientInputNextCheck");

if (ErrorAnalysisCategories.CLIENT_INPUT_ERROR.equals(category)) {
    if (clientInputLikelyCause == null || clientInputNextCheck == null) {
        throw new IllegalArgumentException("LLM response is missing client input guidance");
    }
    investigationPrompt = null;
} else {
    if (investigationPrompt == null) {
        throw new IllegalArgumentException("LLM response is missing or invalid field: investigationPrompt");
    }
    clientInputLikelyCause = null;
    clientInputNextCheck = null;
}
```

Update the OpenAI schema test and implementation to include all five keys in the strict schema.

- [ ] **Step 4: Run the focused LLM tests to verify they pass**

Run:

```bash
/bin/bash -lc 'export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64 && export PATH="$JAVA_HOME/bin:$PATH" && mvn -q -Dtest=ErrorAnalysisPromptFactoryTest,ErrorAnalysisValidatorTest,OpenAiLlmServiceTest,OpenAiResponsesClientTest test'
```

Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add src/main/java/io/errly/backend/infrastructure/llm/ErrorAnalysisPromptFactory.java src/main/java/io/errly/backend/infrastructure/llm/ErrorAnalysisValidator.java src/test/java/io/errly/backend/infrastructure/llm/ErrorAnalysisPromptFactoryTest.java src/test/java/io/errly/backend/infrastructure/llm/ErrorAnalysisValidatorTest.java src/test/java/io/errly/backend/infrastructure/llm/OpenAiLlmServiceTest.java src/test/java/io/errly/backend/infrastructure/llm/OpenAiResponsesClientTest.java
git commit -m "feat: add client input error LLM analysis fields"
```

---

### Task 3: Render The New Card Only For Client Input Error

**Files:**
- Modify: `src/main/java/io/errly/backend/controllers/DashboardController.java`
- Modify: `src/main/resources/templates/error-detail.html`
- Modify: `src/main/resources/templates/dashboard.html`
- Modify: `src/main/resources/templates/email/alert.html`
- Modify: `src/main/resources/templates/email/resolved-returned.html`
- Test: `src/test/java/io/errly/backend/controllers/ErrorDetailControllerTest.java`
- Test: `src/test/java/io/errly/backend/controllers/DashboardBannerTest.java`
- Test: `src/test/java/io/errly/backend/infrastructure/slack/SlackNotificationServiceTest.java`
- Test: `src/test/java/io/errly/backend/infrastructure/discord/DiscordNotificationServiceTest.java`

- [ ] **Step 1: Write the failing rendering tests**

Add controller/template tests proving the new category-specific card is rendered only for `Client Input Error`, while `Backend Bug` still renders the old prompt card.

```java
@Test
@WithMockUser(username = "user@example.com")
void errorDetailRendersClientInputGuidanceInsteadOfInvestigationPrompt() throws Exception {
    User user = buildUserWithId("user-1");
    ErrorDocument error = new ErrorDocument();
    error.setAnalysisStatus(ErrorAnalysisStatus.COMPLETED);
    error.setAnalysisCategory("Client Input Error");
    error.setAnalysisExplanation("The request appears to contain invalid client input rejected during validation.");
    error.setClientInputLikelyCause("A required field or format likely does not match the endpoint contract.");
    error.setClientInputNextCheck("Review the endpoint contract, validation rules, and the 4xx response returned to the client.");

    when(userRepo.findByEmail("user@example.com")).thenReturn(Optional.of(user));
    when(getErrorDetailUseCase.execute(any())).thenReturn(new GetErrorDetailUseCase.Output(error));

    mockMvc.perform(get("/errors/err-1"))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("Likely cause and next check")))
            .andExpect(content().string(containsString("A required field or format likely does not match the endpoint contract.")))
            .andExpect(content().string(not(containsString("Use this prompt in your AI agent to investigate and fix the error."))));
}
```

Add one dashboard test and one notification-formatting test with the same expectation.

- [ ] **Step 2: Run the rendering tests to verify they fail**

Run:

```bash
/bin/bash -lc 'export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64 && export PATH="$JAVA_HOME/bin:$PATH" && mvn -q -Dtest=ErrorDetailControllerTest,DashboardBannerTest,SlackNotificationServiceTest,DiscordNotificationServiceTest test'
```

Expected: FAIL because the controller and templates do not yet expose or render the new client-input-specific fields.

- [ ] **Step 3: Add category-gated model attributes and template branches**

Update `DashboardController` to expose the new fields and booleans:

```java
String clientInputLikelyCause = stringProperty(error, "clientInputLikelyCause");
String clientInputNextCheck = stringProperty(error, "clientInputNextCheck");
boolean clientInputCategory = "Client Input Error".equals(category);
boolean clientInputGuidanceAvailable = clientInputCategory
        && (hasText(clientInputLikelyCause) || hasText(clientInputNextCheck));

model.addAttribute("analysisClientInputCategory", clientInputCategory);
model.addAttribute("analysisClientInputGuidanceAvailable", clientInputGuidanceAvailable);
model.addAttribute("analysisClientInputLikelyCause", clientInputLikelyCause);
model.addAttribute("analysisClientInputNextCheck", clientInputNextCheck);
```

In each template, branch only the final prompt block:

```html
<div th:if="${analysisClientInputCategory and analysisClientInputGuidanceAvailable}">
    <p class="bodies-label">Likely cause and next check</p>
    <div class="analysis-client-input-grid">
        <div th:if="${analysisClientInputLikelyCause != null and !analysisClientInputLikelyCause.isBlank()}">
            <div class="analysis-client-input-label">Likely cause</div>
            <div th:text="${analysisClientInputLikelyCause}"></div>
        </div>
        <div th:if="${analysisClientInputNextCheck != null and !analysisClientInputNextCheck.isBlank()}">
            <div class="analysis-client-input-label">Next check</div>
            <div th:text="${analysisClientInputNextCheck}"></div>
        </div>
    </div>
</div>

<div th:if="${!analysisClientInputCategory and analysisInvestigationPrompt != null and !analysisInvestigationPrompt.isBlank()}">
    <p class="bodies-label">Use this prompt in your AI agent to investigate and fix the error.</p>
    ...
</div>
```

If the category is `Client Input Error` and both fields are missing, suppress the old prompt block completely.

- [ ] **Step 4: Run the rendering tests to verify they pass**

Run:

```bash
/bin/bash -lc 'export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64 && export PATH="$JAVA_HOME/bin:$PATH" && mvn -q -Dtest=ErrorDetailControllerTest,DashboardBannerTest,SlackNotificationServiceTest,DiscordNotificationServiceTest test'
```

Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add src/main/java/io/errly/backend/controllers/DashboardController.java src/main/resources/templates/error-detail.html src/main/resources/templates/dashboard.html src/main/resources/templates/email/alert.html src/main/resources/templates/email/resolved-returned.html src/test/java/io/errly/backend/controllers/ErrorDetailControllerTest.java src/test/java/io/errly/backend/controllers/DashboardBannerTest.java src/test/java/io/errly/backend/infrastructure/slack/SlackNotificationServiceTest.java src/test/java/io/errly/backend/infrastructure/discord/DiscordNotificationServiceTest.java
git commit -m "feat: render client input analysis guidance"
```

---

### Task 4: Run Regression Verification For The Full Feature Slice

**Files:**
- Modify: none
- Test: `src/test/java/io/errly/backend/application/usecase/ingestion/IngestErrorUseCaseTest.java`
- Test: `src/test/java/io/errly/backend/controllers/ErrorDetailControllerTest.java`
- Test: `src/test/java/io/errly/backend/controllers/DashboardBannerTest.java`
- Test: `src/test/java/io/errly/backend/infrastructure/llm/ErrorAnalysisPromptFactoryTest.java`
- Test: `src/test/java/io/errly/backend/infrastructure/llm/ErrorAnalysisValidatorTest.java`
- Test: `src/test/java/io/errly/backend/infrastructure/llm/OpenAiLlmServiceTest.java`
- Test: `src/test/java/io/errly/backend/infrastructure/llm/OpenAiResponsesClientTest.java`
- Test: `src/test/java/io/errly/backend/infrastructure/slack/SlackNotificationServiceTest.java`
- Test: `src/test/java/io/errly/backend/infrastructure/discord/DiscordNotificationServiceTest.java`

- [ ] **Step 1: Run the full focused regression suite**

Run:

```bash
/bin/bash -lc 'export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64 && export PATH="$JAVA_HOME/bin:$PATH" && mvn -q -Dtest=IngestErrorUseCaseTest,ErrorDetailControllerTest,DashboardBannerTest,ErrorAnalysisPromptFactoryTest,ErrorAnalysisValidatorTest,OpenAiLlmServiceTest,OpenAiResponsesClientTest,SlackNotificationServiceTest,DiscordNotificationServiceTest test'
```

Expected: PASS.

- [ ] **Step 2: Verify the non-client-input path is still intact**

Re-read the assertions in `ErrorDetailControllerTest` and `DashboardBannerTest` for `Backend Bug` and confirm they still assert the old prompt copy:

```java
.andExpect(content().string(containsString("Use this prompt in your AI agent to investigate and fix the error.")))
```

Expected: those tests still pass unchanged for non-client-input cases.

- [ ] **Step 3: Commit the verification checkpoint**

```bash
git add -A
git commit -m "test: verify client input analysis regression coverage"
```

---

## Spec Coverage Check

- Category-gated behavior only for `Client Input Error`: covered by Tasks 2 and 3
- Keep existing explanation: preserved by Task 3 rendering branch and Task 2 validator contract
- Replace only the final prompt card: covered by Task 3 template branches
- No body-capture dependency: enforced by Task 2 prompting instructions and no new request-body assumptions
- Preserve all other categories exactly: covered by Task 3 tests and Task 4 regression verification

## Placeholder Scan

- No `TODO` or `TBD`
- Every task names exact files
- Every verification step contains a concrete command
- Every behavior change is category-gated and backed by a test step

## Type Consistency Check

- New result/document fields use the same names across plan tasks:
  - `clientInputLikelyCause`
  - `clientInputNextCheck`
- Controller/template attributes derived from them use:
  - `analysisClientInputLikelyCause`
  - `analysisClientInputNextCheck`
  - `analysisClientInputCategory`
  - `analysisClientInputGuidanceAvailable`


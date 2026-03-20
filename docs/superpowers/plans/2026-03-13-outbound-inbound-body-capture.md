# Outbound & Inbound HTTP Body Capture — Implementation Plan

> **For agentic workers:** REQUIRED: Use superpowers:subagent-driven-development (if subagents available) or superpowers:executing-plans to implement this plan. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Capture, mask, and store request bodies from outbound HTTP calls (RestTemplate, WebClient, Feign) and inbound requests when errors occur, with AI pattern analysis across the last 5 occurrences.

**Architecture:** `BodyMasker` runs in the client lib, masking bodies before they leave the application. Bodies flow through `RequestContext` → `ErrorPayload` → backend JSON. The backend stores a sliding window of 5 bodies per error using MongoDB atomic `$push/$slice`, and triggers async AI analysis when ≥2 bodies accumulate.

**Tech Stack:** Java 17, Spring Boot 3.2, Jackson, Spring WebMVC (`ContentCachingRequestWrapper`), Spring Data MongoDB (`MongoTemplate`), Thymeleaf, JUnit 5, Mockito, WireMock, AssertJ.

**Spec:** `docs/superpowers/specs/2026-03-13-outbound-inbound-body-capture-design.md`

---

## File Map

### `error-tracker-java` — create
- `src/main/java/io/errortracker/BodyMasker.java` — JSON masking + truncation
- `src/main/java/io/errortracker/ErrorTrackerContentCachingFilter.java` — servlet filter wrapping requests
- `src/test/java/io/errortracker/BodyMaskerTest.java` — unit tests for masking
- `src/test/java/io/errortracker/ErrorTrackerContentCachingFilterTest.java` — auto-config + integration tests

### `error-tracker-java` — modify
- `src/main/java/io/errortracker/ErrorTrackerProperties.java` — 4 new fields
- `src/main/java/io/errortracker/OutboundHttpException.java` — add `outboundBody` field + 5-arg constructor
- `src/main/java/io/errortracker/RequestContext.java` — add `outboundBody` + `inboundBody`
- `src/main/java/io/errortracker/ErrorTrackerExceptionHandler.java` — 3-arg constructor, body capture logic
- `src/main/java/io/errortracker/ErrorTrackerAutoConfiguration.java` — wire new beans
- `src/main/java/io/errortracker/ErrorTrackerRestTemplateInterceptor.java` — body capture
- `src/main/java/io/errortracker/ErrorTrackerWebClientFilter.java` — body capture from attribute
- `src/main/java/io/errortracker/ErrorTrackerFeignErrorDecoder.java` — body capture
- `src/test/java/io/errortracker/ErrorTrackerExceptionHandlerTest.java` — update 3 constructor calls + new tests
- `src/test/java/io/errortracker/ErrorTrackerRestTemplateInterceptorTest.java` — extend with body tests
- `src/test/java/io/errortracker/ErrorTrackerWebClientFilterTest.java` — extend with body tests
- `src/test/java/io/errortracker/ErrorTrackerFeignErrorDecoderTest.java` — extend with body tests

### `error-tracker-backend` — create
- `src/main/java/io/errortracker/backend/config/ErrorTrackerBackendConfig.java` — TaskExecutor bean
- `src/test/java/io/errortracker/backend/service/StubLlmServiceTest.java` — extend stub tests

### `error-tracker-backend` — modify
- `src/main/java/io/errortracker/backend/service/LlmService.java` — add default `analyzeBodyPattern`
- `src/main/java/io/errortracker/backend/service/StubLlmService.java` — override `analyzeBodyPattern`
- `src/main/java/io/errortracker/backend/domain/ErrorDocument.java` — 3 new fields
- `src/main/java/io/errortracker/backend/service/ErrorIngestionService.java` — body extraction, sliding window, analysis trigger
- `src/main/resources/templates/error-detail.html` — body display sections
- `src/test/java/io/errortracker/backend/service/ErrorIngestionServiceTest.java` — extend with body tests

---

## Chunk 1: Core lib — properties, BodyMasker, OutboundHttpException, RequestContext

---

### Task 1: Add new properties to `ErrorTrackerProperties`

**Files:**
- Modify: `error-tracker-java/src/main/java/io/errortracker/ErrorTrackerProperties.java`

- [ ] **Step 1: Add the 4 new fields with getters/setters**

Open `ErrorTrackerProperties.java` and add inside the class body:

```java
private boolean captureOutboundHttpBody = false;
private boolean captureInboundHttpBody  = false;
private List<String> maskFields         = java.util.Collections.emptyList();
private int bodyMaxChars                = 2048;

public boolean isCaptureOutboundHttpBody() { return captureOutboundHttpBody; }
public void setCaptureOutboundHttpBody(boolean v) { this.captureOutboundHttpBody = v; }
public boolean isCaptureInboundHttpBody() { return captureInboundHttpBody; }
public void setCaptureInboundHttpBody(boolean v) { this.captureInboundHttpBody = v; }
public List<String> getMaskFields() { return maskFields; }
public void setMaskFields(List<String> v) { this.maskFields = v; }
public int getBodyMaxChars() { return bodyMaxChars; }
public void setBodyMaxChars(int v) { this.bodyMaxChars = v; }
```

Add `java.util.List` to the imports if not already present.

- [ ] **Step 2: Run existing properties tests to confirm nothing broke**

```bash
cd error-tracker-java && mvn test -pl . -Dtest=ErrorTrackerPropertiesTest -q
```

Expected: `BUILD SUCCESS`

- [ ] **Step 3: Commit**

```bash
git add error-tracker-java/src/main/java/io/errortracker/ErrorTrackerProperties.java
git commit -m "Add body capture config properties to ErrorTrackerProperties"
```

---

### Task 2: Add `outboundBody` to `OutboundHttpException`

**Files:**
- Modify: `error-tracker-java/src/main/java/io/errortracker/OutboundHttpException.java`
- Test: `error-tracker-java/src/test/java/io/errortracker/OutboundHttpExceptionTest.java`

- [ ] **Step 1: Write the failing test**

Open `OutboundHttpExceptionTest.java` and add:

```java
@Test
void storesOutboundBodyWhenProvided() {
    OutboundHttpException ex = new OutboundHttpException("POST", "https://api.x.com/pay", 422, null, "{\"amount\":100}");
    assertThat(ex.getOutboundBody()).isEqualTo("{\"amount\":100}");
}

@Test
void outboundBodyIsNullWhenFourArgConstructorUsed() {
    OutboundHttpException ex = new OutboundHttpException("GET", "https://api.x.com", 404, null);
    assertThat(ex.getOutboundBody()).isNull();
}
```

- [ ] **Step 2: Run to verify failure**

```bash
cd error-tracker-java && mvn test -pl . -Dtest=OutboundHttpExceptionTest -q
```

Expected: FAIL — `getOutboundBody()` does not exist yet.

- [ ] **Step 3: Implement**

In `OutboundHttpException.java`:
1. Add field: `private final String outboundBody;`
2. Change existing constructor to delegate:
```java
public OutboundHttpException(String httpMethod, String url, Integer statusCode, Throwable cause) {
    this(httpMethod, url, statusCode, cause, null);
}
```
3. Add new constructor:
```java
public OutboundHttpException(String httpMethod, String url, Integer statusCode, Throwable cause, String outboundBody) {
    super("HTTP call failed - " + httpMethod + " " + url, cause);
    this.url = url;
    this.httpMethod = httpMethod;
    this.statusCode = statusCode;
    this.outboundBody = outboundBody;
}
```
4. Add getter: `public String getOutboundBody() { return outboundBody; }`

- [ ] **Step 4: Run all lib tests**

```bash
cd error-tracker-java && mvn test -q
```

Expected: `BUILD SUCCESS` — all existing tests still pass (they use the 4-arg constructor which now delegates).

- [ ] **Step 5: Commit**

```bash
git add error-tracker-java/src/main/java/io/errortracker/OutboundHttpException.java \
        error-tracker-java/src/test/java/io/errortracker/OutboundHttpExceptionTest.java
git commit -m "Add outboundBody field to OutboundHttpException"
```

---

### Task 3: Add `outboundBody` and `inboundBody` to `RequestContext`

**Files:**
- Modify: `error-tracker-java/src/main/java/io/errortracker/RequestContext.java`

- [ ] **Step 1: Add fields and accessors**

In `RequestContext.java`, add:

```java
private String outboundBody;
private String inboundBody;

public String getOutboundBody() { return outboundBody; }
public void setOutboundBody(String v) { this.outboundBody = v; }
public String getInboundBody() { return inboundBody; }
public void setInboundBody(String v) { this.inboundBody = v; }
```

- [ ] **Step 2: Run all lib tests**

```bash
cd error-tracker-java && mvn test -q
```

Expected: `BUILD SUCCESS`

- [ ] **Step 3: Commit**

```bash
git add error-tracker-java/src/main/java/io/errortracker/RequestContext.java
git commit -m "Add outboundBody and inboundBody to RequestContext"
```

---

### Task 4: Create `BodyMasker`

**Files:**
- Create: `error-tracker-java/src/main/java/io/errortracker/BodyMasker.java`
- Create: `error-tracker-java/src/test/java/io/errortracker/BodyMaskerTest.java`

- [ ] **Step 1: Write all failing tests**

Create `BodyMaskerTest.java`:

```java
package io.errortracker;

import org.junit.jupiter.api.Test;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class BodyMaskerTest {

    ErrorTrackerProperties props(List<String> maskFields, int maxChars) {
        ErrorTrackerProperties p = new ErrorTrackerProperties();
        p.setMaskFields(maskFields);
        p.setBodyMaxChars(maxChars);
        return p;
    }

    @Test
    void nullBodyReturnsNull() {
        BodyMasker masker = new BodyMasker(props(List.of(), 2048));
        assertThat(masker.mask(null, "application/json")).isNull();
    }

    @Test
    void emptyBodyReturnsNull() {
        BodyMasker masker = new BodyMasker(props(List.of(), 2048));
        assertThat(masker.mask(new byte[0], "application/json")).isNull();
    }

    @Test
    void nonJsonContentTypeReturnsOmittedMessage() {
        BodyMasker masker = new BodyMasker(props(List.of(), 2048));
        byte[] body = "{\"key\":\"val\"}".getBytes(StandardCharsets.UTF_8);
        assertThat(masker.mask(body, "application/x-www-form-urlencoded"))
            .isEqualTo("[non-JSON body omitted]");
    }

    @Test
    void nullContentTypeReturnsOmittedMessage() {
        BodyMasker masker = new BodyMasker(props(List.of(), 2048));
        byte[] body = "{\"key\":\"val\"}".getBytes(StandardCharsets.UTF_8);
        assertThat(masker.mask(body, null)).isEqualTo("[non-JSON body omitted]");
    }

    @Test
    void invalidJsonReturnsUnparseableMessage() {
        BodyMasker masker = new BodyMasker(props(List.of(), 2048));
        byte[] body = "not json".getBytes(StandardCharsets.UTF_8);
        assertThat(masker.mask(body, "application/json")).isEqualTo("[unparseable body]");
    }

    @Test
    void masksConfiguredTopLevelFields() {
        BodyMasker masker = new BodyMasker(props(List.of("password", "token"), 2048));
        byte[] body = "{\"email\":\"a@b.com\",\"password\":\"secret123\",\"token\":\"abc\"}".getBytes(StandardCharsets.UTF_8);
        String result = masker.mask(body, "application/json");
        assertThat(result).contains("\"password\":\"***\"");
        assertThat(result).contains("\"token\":\"***\"");
        assertThat(result).contains("\"email\":\"a@b.com\"");
    }

    @Test
    void doesNotMaskUnlistedFields() {
        BodyMasker masker = new BodyMasker(props(List.of("password"), 2048));
        byte[] body = "{\"amount\":100,\"password\":\"s3cr3t\"}".getBytes(StandardCharsets.UTF_8);
        String result = masker.mask(body, "application/json");
        assertThat(result).contains("\"amount\":100");
        assertThat(result).contains("\"password\":\"***\"");
    }

    @Test
    void truncatesLongBodyAndAppendsSuffix() {
        BodyMasker masker = new BodyMasker(props(List.of(), 20));
        byte[] body = "{\"key\":\"a very long value that exceeds limit\"}".getBytes(StandardCharsets.UTF_8);
        String result = masker.mask(body, "application/json");
        assertThat(result).endsWith(" [truncated]");
        assertThat(result.replace(" [truncated]", "")).hasSize(20);
    }

    @Test
    void doesNotTruncateBodyWithinLimit() {
        BodyMasker masker = new BodyMasker(props(List.of(), 2048));
        String json = "{\"key\":\"value\"}";
        byte[] body = json.getBytes(StandardCharsets.UTF_8);
        String result = masker.mask(body, "application/json");
        assertThat(result).doesNotContain("[truncated]");
    }

    @Test
    void contentTypeWithCharsetStillMatches() {
        BodyMasker masker = new BodyMasker(props(List.of(), 2048));
        byte[] body = "{\"x\":1}".getBytes(StandardCharsets.UTF_8);
        assertThat(masker.mask(body, "application/json; charset=utf-8")).isNotEqualTo("[non-JSON body omitted]");
    }
}
```

- [ ] **Step 2: Run to verify all fail**

```bash
cd error-tracker-java && mvn test -pl . -Dtest=BodyMaskerTest -q
```

Expected: FAIL — `BodyMasker` class does not exist.

- [ ] **Step 3: Implement `BodyMasker`**

Create `BodyMasker.java`:

```java
package io.errortracker;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.TextNode;

public class BodyMasker {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final ErrorTrackerProperties properties;

    public BodyMasker(ErrorTrackerProperties properties) {
        this.properties = properties;
    }

    public String mask(byte[] body, String contentType) {
        if (body == null || body.length == 0) return null;
        if (contentType == null || !contentType.contains("application/json")) {
            return "[non-JSON body omitted]";
        }
        try {
            JsonNode node = MAPPER.readTree(body);
            if (node instanceof ObjectNode obj) {
                for (String field : properties.getMaskFields()) {
                    if (obj.has(field)) {
                        obj.set(field, TextNode.valueOf("***"));
                    }
                }
            }
            String result = MAPPER.writeValueAsString(node);
            if (result.length() > properties.getBodyMaxChars()) {
                return result.substring(0, properties.getBodyMaxChars()) + " [truncated]";
            }
            return result;
        } catch (Exception e) {
            return "[unparseable body]";
        }
    }
}
```

- [ ] **Step 4: Run tests**

```bash
cd error-tracker-java && mvn test -pl . -Dtest=BodyMaskerTest -q
```

Expected: `BUILD SUCCESS`

- [ ] **Step 5: Commit**

```bash
git add error-tracker-java/src/main/java/io/errortracker/BodyMasker.java \
        error-tracker-java/src/test/java/io/errortracker/BodyMaskerTest.java
git commit -m "Add BodyMasker with JSON masking and truncation"
```

---

## Chunk 2: Lib — exception handler, filter, auto-config

---

### Task 5: Update `ErrorTrackerExceptionHandler`

**Files:**
- Modify: `error-tracker-java/src/main/java/io/errortracker/ErrorTrackerExceptionHandler.java`
- Modify: `error-tracker-java/src/test/java/io/errortracker/ErrorTrackerExceptionHandlerTest.java`

- [ ] **Step 1: Update the 3 existing test instantiations to use the new 3-arg constructor**

In `ErrorTrackerExceptionHandlerTest.java`, replace every occurrence of:
```java
new ErrorTrackerExceptionHandler(sender)
```
with:
```java
new ErrorTrackerExceptionHandler(sender, mock(BodyMasker.class), mock(ErrorTrackerProperties.class))
```

Add imports: `import static org.mockito.Mockito.mock;`

- [ ] **Step 2: Add new test cases for body capture**

At the end of `ErrorTrackerExceptionHandlerTest.java`, add:

```java
@Test
void transfersOutboundBodyFromOutboundHttpException() {
    ErrorSender sender = mock(ErrorSender.class);
    ErrorTrackerProperties props = mock(ErrorTrackerProperties.class);
    ErrorTrackerExceptionHandler handler = new ErrorTrackerExceptionHandler(sender, mock(BodyMasker.class), props);

    OutboundHttpException ex = new OutboundHttpException("POST", "https://api.x.com/pay", 422, null, "{\"amount\":100}");
    jakarta.servlet.http.HttpServletRequest request = mock(jakarta.servlet.http.HttpServletRequest.class);
    when(request.getRequestURI()).thenReturn("/checkout");
    when(request.getMethod()).thenReturn("POST");

    assertThatThrownBy(() -> handler.handle(ex, request)).isInstanceOf(RuntimeException.class);

    ArgumentCaptor<ErrorPayload> captor = ArgumentCaptor.forClass(ErrorPayload.class);
    verify(sender).sendAsync(captor.capture());
    assertThat(captor.getValue().getRequest().getOutboundBody()).isEqualTo("{\"amount\":100}");
}

@Test
void capturesInboundBodyFromContentCachingWrapper() throws Exception {
    ErrorSender sender = mock(ErrorSender.class);
    BodyMasker masker = mock(BodyMasker.class);
    ErrorTrackerProperties props = mock(ErrorTrackerProperties.class);
    when(props.isCaptureInboundHttpBody()).thenReturn(true);
    when(masker.mask(any(), any())).thenReturn("{\"masked\":true}");

    ErrorTrackerExceptionHandler handler = new ErrorTrackerExceptionHandler(sender, masker, props);

    org.springframework.mock.web.MockHttpServletRequest mockReq = new org.springframework.mock.web.MockHttpServletRequest();
    mockReq.setContent("{\"user\":\"alice\"}".getBytes());
    mockReq.setContentType("application/json");
    org.springframework.web.util.ContentCachingRequestWrapper wrapper =
        new org.springframework.web.util.ContentCachingRequestWrapper(mockReq);
    // trigger caching by reading
    wrapper.getInputStream().readAllBytes();

    assertThatThrownBy(() -> handler.handle(new RuntimeException("test"), wrapper))
        .isInstanceOf(RuntimeException.class);

    ArgumentCaptor<ErrorPayload> captor = ArgumentCaptor.forClass(ErrorPayload.class);
    verify(sender).sendAsync(captor.capture());
    assertThat(captor.getValue().getRequest().getInboundBody()).isEqualTo("{\"masked\":true}");
}
```

Add import: `import static org.mockito.ArgumentMatchers.any;` and `import org.mockito.ArgumentCaptor;` if not already present.

- [ ] **Step 3: Run to verify failures**

```bash
cd error-tracker-java && mvn test -pl . -Dtest=ErrorTrackerExceptionHandlerTest -q
```

Expected: FAIL — constructor mismatch and new methods don't exist yet.

- [ ] **Step 4: Update `ErrorTrackerExceptionHandler`**

Replace the constructor and update the `handle()` method:

```java
package io.errortracker;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.util.ContentCachingRequestWrapper;

@RestControllerAdvice
public class ErrorTrackerExceptionHandler {

    private final ErrorSender sender;
    private final BodyMasker bodyMasker;
    private final ErrorTrackerProperties properties;

    public ErrorTrackerExceptionHandler(ErrorSender sender, BodyMasker bodyMasker, ErrorTrackerProperties properties) {
        this.sender = sender;
        this.bodyMasker = bodyMasker;
        this.properties = properties;
    }

    @ExceptionHandler(Exception.class)
    public void handle(Exception ex, HttpServletRequest request) {
        ErrorPayload payload = ErrorPayload.from(ex);
        if (request != null) {
            RequestContext ctx = new RequestContext(
                request.getRequestURI(),
                request.getMethod(),
                500
            );
            if (ex instanceof OutboundHttpException outbound) {
                ctx.setOutboundUrl(outbound.getUrl());
                ctx.setOutboundMethod(outbound.getHttpMethod());
                ctx.setOutboundStatusCode(outbound.getStatusCode());
                ctx.setOutboundBody(outbound.getOutboundBody());
            }
            if (properties.isCaptureInboundHttpBody()
                    && request instanceof ContentCachingRequestWrapper wrapper) {
                ctx.setInboundBody(bodyMasker.mask(wrapper.getContentAsByteArray(), request.getContentType()));
            }
            payload.setRequest(ctx);
        }
        sender.sendAsync(payload);
        if (ex instanceof RuntimeException re) throw re;
        throw new RuntimeException(ex);
    }
}
```

- [ ] **Step 5: Run all handler tests**

```bash
cd error-tracker-java && mvn test -pl . -Dtest=ErrorTrackerExceptionHandlerTest -q
```

Expected: `BUILD SUCCESS`

- [ ] **Step 6: Run full lib tests**

```bash
cd error-tracker-java && mvn test -q
```

Expected: `BUILD SUCCESS`

- [ ] **Step 7: Commit**

```bash
git add error-tracker-java/src/main/java/io/errortracker/ErrorTrackerExceptionHandler.java \
        error-tracker-java/src/test/java/io/errortracker/ErrorTrackerExceptionHandlerTest.java
git commit -m "Update ErrorTrackerExceptionHandler to capture inbound/outbound bodies"
```

---

### Task 6: Create `ErrorTrackerContentCachingFilter` and auto-config wire-up

**Files:**
- Create: `error-tracker-java/src/main/java/io/errortracker/ErrorTrackerContentCachingFilter.java`
- Create: `error-tracker-java/src/test/java/io/errortracker/ErrorTrackerContentCachingFilterTest.java`
- Modify: `error-tracker-java/src/main/java/io/errortracker/ErrorTrackerAutoConfiguration.java`

- [ ] **Step 1: Write failing tests**

Create `ErrorTrackerContentCachingFilterTest.java`:

```java
package io.errortracker;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.web.servlet.FilterRegistrationBean;

import static org.assertj.core.api.Assertions.assertThat;

class ErrorTrackerContentCachingFilterTest {

    ApplicationContextRunner runner = new ApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(ErrorTrackerAutoConfiguration.class))
        .withPropertyValues(
            "error-tracker.endpoint=http://localhost:8080",
            "error-tracker.api-key=test-key"
        );

    @Test
    void filterBeanNotRegisteredByDefault() {
        runner.run(ctx ->
            assertThat(ctx).doesNotHaveBean(FilterRegistrationBean.class)
        );
    }

    @Test
    void filterBeanRegisteredWhenPropertyEnabled() {
        runner.withPropertyValues("error-tracker.capture-inbound-http-body=true")
            .run(ctx ->
                assertThat(ctx).hasSingleBean(FilterRegistrationBean.class)
            );
    }
}
```

- [ ] **Step 2: Run to verify failure**

```bash
cd error-tracker-java && mvn test -pl . -Dtest=ErrorTrackerContentCachingFilterTest -q
```

Expected: FAIL — `ErrorTrackerContentCachingFilter` doesn't exist; auto-config wiring is wrong.

- [ ] **Step 3: Create `ErrorTrackerContentCachingFilter`**

```java
package io.errortracker;

import jakarta.servlet.*;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.util.ContentCachingRequestWrapper;

import java.io.IOException;

public class ErrorTrackerContentCachingFilter implements Filter {

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        chain.doFilter(new ContentCachingRequestWrapper((HttpServletRequest) request), response);
    }
}
```

- [ ] **Step 4: Update `ErrorTrackerAutoConfiguration`**

Add imports at top:
```java
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.core.Ordered;
```

In the root class body:

1. Add `bodyMasker` bean (before the `errorTrackerExceptionHandler` bean):
```java
@Bean
public BodyMasker bodyMasker(ErrorTrackerProperties props) {
    return new BodyMasker(props);
}
```

2. **Replace** the existing `errorTrackerExceptionHandler` bean:
```java
@Bean
public ErrorTrackerExceptionHandler errorTrackerExceptionHandler(
        ErrorSender sender, BodyMasker bodyMasker, ErrorTrackerProperties props) {
    return new ErrorTrackerExceptionHandler(sender, bodyMasker, props);
}
```

3. Add the filter bean (at root level, after the handler bean):
```java
@Bean
@ConditionalOnProperty(name = "error-tracker.capture-inbound-http-body", havingValue = "true")
public FilterRegistrationBean<ErrorTrackerContentCachingFilter> errorTrackerContentCachingFilter() {
    var bean = new FilterRegistrationBean<>(new ErrorTrackerContentCachingFilter());
    bean.setOrder(Ordered.HIGHEST_PRECEDENCE);
    return bean;
}
```

4. In `RestTemplateConfig`, update the customizer to inject `BodyMasker`:
```java
@Bean
public RestTemplateCustomizer errorTrackerRestTemplateCustomizer(
        ErrorTrackerProperties props, BodyMasker bodyMasker) {
    return restTemplate -> {
        restTemplate.getInterceptors().add(new ErrorTrackerRestTemplateInterceptor(props, bodyMasker));
        restTemplate.setErrorHandler(new ErrorTrackerResponseErrorHandler());
    };
}
```

5. In `WebClientConfig`, update the filter bean:
```java
@Bean
public ErrorTrackerWebClientFilter errorTrackerWebClientFilter(
        ErrorTrackerProperties props, BodyMasker bodyMasker) {
    return new ErrorTrackerWebClientFilter(props, bodyMasker);
}

@Bean
public org.springframework.boot.web.reactive.function.client.WebClientCustomizer errorTrackerWebClientCustomizer(
        ErrorTrackerWebClientFilter filter) {
    return builder -> builder.filter(filter);
}
```

6. In `FeignConfig`, update the decoder bean:
```java
@Bean
@ConditionalOnMissingBean(feign.codec.ErrorDecoder.class)
public ErrorTrackerFeignErrorDecoder errorTrackerFeignErrorDecoder(
        ErrorTrackerProperties props, BodyMasker bodyMasker) {
    return new ErrorTrackerFeignErrorDecoder(props, bodyMasker);
}
```

- [ ] **Step 5: Run filter tests**

```bash
cd error-tracker-java && mvn test -pl . -Dtest=ErrorTrackerContentCachingFilterTest -q
```

Expected: FAIL — interceptors still use no-arg constructors. That's OK — we'll fix in the next tasks. Focus here: the filter bean registration tests.

Note: If the tests fail because other beans fail to initialize (constructors mismatch), address those first by completing Tasks 7-9, then return to verify this test.

- [ ] **Step 6: Commit current state**

```bash
git add error-tracker-java/src/main/java/io/errortracker/ErrorTrackerContentCachingFilter.java \
        error-tracker-java/src/main/java/io/errortracker/ErrorTrackerAutoConfiguration.java \
        error-tracker-java/src/test/java/io/errortracker/ErrorTrackerContentCachingFilterTest.java
git commit -m "Add ContentCachingFilter and wire BodyMasker into auto-config"
```

---

## Chunk 3: Interceptors — body capture for RestTemplate, WebClient, Feign

---

### Task 7: Update `ErrorTrackerRestTemplateInterceptor`

**Files:**
- Modify: `error-tracker-java/src/main/java/io/errortracker/ErrorTrackerRestTemplateInterceptor.java`
- Modify: `error-tracker-java/src/test/java/io/errortracker/ErrorTrackerRestTemplateInterceptorTest.java`

- [ ] **Step 1: Add body capture tests**

In `ErrorTrackerRestTemplateInterceptorTest.java`, add a field at the top and update the interceptor field:

```java
// Replace the existing:
//   private final ErrorTrackerRestTemplateInterceptor interceptor = new ErrorTrackerRestTemplateInterceptor();
// with:
private ErrorTrackerProperties propsEnabled() {
    ErrorTrackerProperties p = new ErrorTrackerProperties();
    p.setCaptureOutboundHttpBody(true);
    p.setMaskFields(java.util.List.of());
    p.setBodyMaxChars(2048);
    return p;
}
private ErrorTrackerProperties propsDisabled() {
    return new ErrorTrackerProperties(); // captureOutboundHttpBody defaults to false
}
private BodyMasker masker(ErrorTrackerProperties props) {
    return new BodyMasker(props);
}
```

Update the existing `interceptor` field:
```java
private final ErrorTrackerRestTemplateInterceptor interceptor =
    new ErrorTrackerRestTemplateInterceptor(propsDisabled(), masker(propsDisabled()));
```

Add new test methods:

```java
@Test
void capturesBodyWhenEnabled() throws Exception {
    ErrorTrackerProperties props = propsEnabled();
    ErrorTrackerRestTemplateInterceptor i = new ErrorTrackerRestTemplateInterceptor(props, masker(props));

    HttpRequest request = mockRequest("POST", "https://api.example.com/pay");
    when(request.getHeaders()).thenReturn(new org.springframework.http.HttpHeaders());
    ClientHttpRequestExecution execution = mock(ClientHttpRequestExecution.class);
    when(execution.execute(any(), any())).thenThrow(new IOException("fail"));

    byte[] body = "{\"amount\":50}".getBytes();
    assertThatThrownBy(() -> i.intercept(request, body, execution))
        .isInstanceOf(OutboundHttpException.class)
        .satisfies(ex -> assertThat(((OutboundHttpException) ex).getOutboundBody())
            .isEqualTo("{\"amount\":50}"));
}

@Test
void bodyIsNullWhenDisabled() throws Exception {
    ErrorTrackerRestTemplateInterceptor i =
        new ErrorTrackerRestTemplateInterceptor(propsDisabled(), masker(propsDisabled()));

    HttpRequest request = mockRequest("POST", "https://api.example.com/pay");
    ClientHttpRequestExecution execution = mock(ClientHttpRequestExecution.class);
    when(execution.execute(any(), any())).thenThrow(new IOException("fail"));

    byte[] body = "{\"amount\":50}".getBytes();
    assertThatThrownBy(() -> i.intercept(request, body, execution))
        .isInstanceOf(OutboundHttpException.class)
        .satisfies(ex -> assertThat(((OutboundHttpException) ex).getOutboundBody()).isNull());
}

@Test
void attachesBodyWhenOutboundHttpExceptionThrownByErrorHandler() throws Exception {
    ErrorTrackerProperties props = propsEnabled();
    props.setMaskFields(java.util.List.of());
    ErrorTrackerRestTemplateInterceptor i = new ErrorTrackerRestTemplateInterceptor(props, masker(props));

    HttpRequest request = mockRequest("POST", "https://api.example.com/pay");
    when(request.getHeaders()).thenReturn(new org.springframework.http.HttpHeaders());
    ClientHttpRequestExecution execution = mock(ClientHttpRequestExecution.class);
    OutboundHttpException fromHandler = new OutboundHttpException("POST", "https://api.example.com/pay", 422, null);
    when(execution.execute(any(), any())).thenThrow(fromHandler);

    byte[] body = "{\"x\":1}".getBytes();
    assertThatThrownBy(() -> i.intercept(request, body, execution))
        .isInstanceOf(OutboundHttpException.class)
        .satisfies(ex -> assertThat(((OutboundHttpException) ex).getOutboundBody()).isNotNull());
}
```

Add import: `import org.springframework.http.HttpHeaders;` if needed.

- [ ] **Step 2: Run to verify failures**

```bash
cd error-tracker-java && mvn test -pl . -Dtest=ErrorTrackerRestTemplateInterceptorTest -q
```

Expected: FAIL — constructor mismatch and `getOutboundBody()` assertions fail.

- [ ] **Step 3: Update `ErrorTrackerRestTemplateInterceptor`**

Replace the full class body:

```java
package io.errortracker;

import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.web.client.HttpStatusCodeException;

import java.io.IOException;

public class ErrorTrackerRestTemplateInterceptor implements ClientHttpRequestInterceptor {

    private final ErrorTrackerProperties properties;
    private final BodyMasker bodyMasker;

    public ErrorTrackerRestTemplateInterceptor(ErrorTrackerProperties properties, BodyMasker bodyMasker) {
        this.properties = properties;
        this.bodyMasker = bodyMasker;
    }

    @Override
    public ClientHttpResponse intercept(HttpRequest request, byte[] body, ClientHttpRequestExecution execution)
            throws IOException {
        String method = request.getMethod().name();
        String url = request.getURI().toString();

        String capturedBody = properties.isCaptureOutboundHttpBody()
            ? bodyMasker.mask(body, request.getHeaders().getFirst("Content-Type"))
            : null;
        final String finalBody = capturedBody;

        try {
            return execution.execute(request, body);
        } catch (OutboundHttpException ex) {
            throw new OutboundHttpException(ex.getHttpMethod(), ex.getUrl(), ex.getStatusCode(), ex.getCause(), finalBody);
        } catch (HttpStatusCodeException ex) {
            throw new OutboundHttpException(method, url, ex.getStatusCode().value(), ex, finalBody);
        } catch (IOException ex) {
            throw new OutboundHttpException(method, url, null, ex, finalBody);
        }
    }
}
```

- [ ] **Step 4: Run all RestTemplate tests**

```bash
cd error-tracker-java && mvn test -pl . -Dtest=ErrorTrackerRestTemplateInterceptorTest -q
```

Expected: `BUILD SUCCESS`

- [ ] **Step 5: Run full lib suite**

```bash
cd error-tracker-java && mvn test -q
```

Expected: `BUILD SUCCESS`

- [ ] **Step 6: Commit**

```bash
git add error-tracker-java/src/main/java/io/errortracker/ErrorTrackerRestTemplateInterceptor.java \
        error-tracker-java/src/test/java/io/errortracker/ErrorTrackerRestTemplateInterceptorTest.java
git commit -m "Capture outbound body in RestTemplate interceptor"
```

---

### Task 8: Update `ErrorTrackerWebClientFilter`

**Files:**
- Modify: `error-tracker-java/src/main/java/io/errortracker/ErrorTrackerWebClientFilter.java`
- Modify: `error-tracker-java/src/test/java/io/errortracker/ErrorTrackerWebClientFilterTest.java`

- [ ] **Step 1: Read existing WebClient filter test to understand helper patterns**

Open `ErrorTrackerWebClientFilterTest.java` to understand how it sets up `ClientRequest` mocks (the test uses reactive `WebTestClient` or manual `ClientRequest` builders — follow the same pattern).

- [ ] **Step 2: Add body capture tests**

In `ErrorTrackerWebClientFilterTest.java`, add:

```java
private ErrorTrackerProperties propsEnabled() {
    ErrorTrackerProperties p = new ErrorTrackerProperties();
    p.setCaptureOutboundHttpBody(true);
    p.setMaskFields(java.util.List.of());
    p.setBodyMaxChars(2048);
    return p;
}
private ErrorTrackerProperties propsDisabled() { return new ErrorTrackerProperties(); }

@Test
void capturesBodyFromRequestAttributeWhenEnabled() {
    ErrorTrackerProperties props = propsEnabled();
    ErrorTrackerWebClientFilter filter = new ErrorTrackerWebClientFilter(props, new BodyMasker(props));

    ClientRequest request = ClientRequest.create(org.springframework.http.HttpMethod.POST,
            java.net.URI.create("https://api.x.com/pay"))
        .attribute("error-tracker.request-body", "{\"amount\":99}")
        .header("Content-Type", "application/json")
        .build();

    ExchangeFunction exchange = r -> Mono.error(new java.io.IOException("network fail"));

    reactor.test.StepVerifier.create(filter.filter(request, exchange))
        .expectErrorSatisfies(ex -> {
            assertThat(ex).isInstanceOf(OutboundHttpException.class);
            assertThat(((OutboundHttpException) ex).getOutboundBody()).isEqualTo("{\"amount\":99}");
        })
        .verify();
}

@Test
void bodyIsNullWhenAttributeAbsent() {
    ErrorTrackerProperties props = propsEnabled();
    ErrorTrackerWebClientFilter filter = new ErrorTrackerWebClientFilter(props, new BodyMasker(props));

    ClientRequest request = ClientRequest.create(org.springframework.http.HttpMethod.POST,
            java.net.URI.create("https://api.x.com/pay"))
        .build();

    ExchangeFunction exchange = r -> Mono.error(new java.io.IOException("fail"));

    reactor.test.StepVerifier.create(filter.filter(request, exchange))
        .expectErrorSatisfies(ex -> {
            assertThat(ex).isInstanceOf(OutboundHttpException.class);
            assertThat(((OutboundHttpException) ex).getOutboundBody()).isNull();
        })
        .verify();
}

@Test
void bodyIsNullWhenDisabled() {
    ErrorTrackerWebClientFilter filter =
        new ErrorTrackerWebClientFilter(propsDisabled(), new BodyMasker(propsDisabled()));

    ClientRequest request = ClientRequest.create(org.springframework.http.HttpMethod.POST,
            java.net.URI.create("https://api.x.com/pay"))
        .attribute("error-tracker.request-body", "{\"amount\":99}")
        .build();

    ExchangeFunction exchange = r -> Mono.error(new java.io.IOException("fail"));

    reactor.test.StepVerifier.create(filter.filter(request, exchange))
        .expectErrorSatisfies(ex ->
            assertThat(((OutboundHttpException) ex).getOutboundBody()).isNull()
        )
        .verify();
}
```

Add necessary imports at the top of the test file.

- [ ] **Step 3: Run to verify failures**

```bash
cd error-tracker-java && mvn test -pl . -Dtest=ErrorTrackerWebClientFilterTest -q
```

Expected: FAIL — constructor mismatch.

- [ ] **Step 4: Update `ErrorTrackerWebClientFilter`**

Replace the full class:

```java
package io.errortracker;

import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.ExchangeFilterFunction;
import org.springframework.web.reactive.function.client.ExchangeFunction;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.Exceptions;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;

public class ErrorTrackerWebClientFilter implements ExchangeFilterFunction {

    private final ErrorTrackerProperties properties;
    private final BodyMasker bodyMasker;

    public ErrorTrackerWebClientFilter(ErrorTrackerProperties properties, BodyMasker bodyMasker) {
        this.properties = properties;
        this.bodyMasker = bodyMasker;
    }

    @Override
    public Mono<ClientResponse> filter(ClientRequest request, ExchangeFunction next) {
        String method = request.method().name();
        String url = request.url().toString();

        String rawBody = properties.isCaptureOutboundHttpBody()
            ? (String) request.attribute("error-tracker.request-body").orElse(null)
            : null;
        final String finalBody = rawBody != null
            ? bodyMasker.mask(rawBody.getBytes(StandardCharsets.UTF_8), request.headers().getFirst("Content-Type"))
            : null;

        return next.exchange(request)
            .flatMap(response -> {
                if (response.statusCode().isError()) {
                    int statusCode = response.statusCode().value();
                    return response.releaseBody()
                        .then(Mono.error(new OutboundHttpException(method, url, statusCode, null, finalBody)));
                }
                return Mono.just(response);
            })
            .onErrorMap(
                e -> !(e instanceof OutboundHttpException) && !Exceptions.isCancel(e),
                e -> new OutboundHttpException(method, url, null, e, finalBody)
            );
    }
}
```

- [ ] **Step 5: Run WebClient tests**

```bash
cd error-tracker-java && mvn test -pl . -Dtest=ErrorTrackerWebClientFilterTest -q
```

Expected: `BUILD SUCCESS`

- [ ] **Step 6: Run full suite**

```bash
cd error-tracker-java && mvn test -q
```

Expected: `BUILD SUCCESS`

- [ ] **Step 7: Commit**

```bash
git add error-tracker-java/src/main/java/io/errortracker/ErrorTrackerWebClientFilter.java \
        error-tracker-java/src/test/java/io/errortracker/ErrorTrackerWebClientFilterTest.java
git commit -m "Capture outbound body in WebClient filter via request attribute"
```

---

### Task 9: Update `ErrorTrackerFeignErrorDecoder`

**Files:**
- Modify: `error-tracker-java/src/main/java/io/errortracker/ErrorTrackerFeignErrorDecoder.java`
- Modify: `error-tracker-java/src/test/java/io/errortracker/ErrorTrackerFeignErrorDecoderTest.java`

- [ ] **Step 1: Add body capture tests**

In `ErrorTrackerFeignErrorDecoderTest.java`, add helper methods and test cases:

```java
private ErrorTrackerProperties propsEnabled() {
    ErrorTrackerProperties p = new ErrorTrackerProperties();
    p.setCaptureOutboundHttpBody(true);
    p.setMaskFields(java.util.List.of());
    p.setBodyMaxChars(2048);
    return p;
}

@Test
void capturesBodyFromFeignRequestWhenEnabled() {
    ErrorTrackerProperties props = propsEnabled();
    ErrorTrackerFeignErrorDecoder decoder = new ErrorTrackerFeignErrorDecoder(props, new BodyMasker(props));

    feign.Request feignRequest = feign.Request.create(
        feign.Request.HttpMethod.POST,
        "https://api.x.com/pay",
        java.util.Map.of("Content-Type", java.util.List.of("application/json")),
        "{\"amount\":10}".getBytes(),
        java.nio.charset.StandardCharsets.UTF_8,
        null
    );
    feign.Response response = feign.Response.builder()
        .status(422)
        .request(feignRequest)
        .headers(java.util.Map.of())
        .build();

    Exception result = decoder.decode("SomeClient#pay()", response);

    assertThat(result).isInstanceOf(OutboundHttpException.class);
    assertThat(((OutboundHttpException) result).getOutboundBody()).isEqualTo("{\"amount\":10}");
}

@Test
void bodyIsNullWhenRequestHasNoBody() {
    ErrorTrackerProperties props = propsEnabled();
    ErrorTrackerFeignErrorDecoder decoder = new ErrorTrackerFeignErrorDecoder(props, new BodyMasker(props));

    feign.Request feignRequest = feign.Request.create(
        feign.Request.HttpMethod.GET,
        "https://api.x.com/items",
        java.util.Map.of(),
        null, // no body
        null,
        null
    );
    feign.Response response = feign.Response.builder()
        .status(404)
        .request(feignRequest)
        .headers(java.util.Map.of())
        .build();

    Exception result = decoder.decode("SomeClient#get()", response);

    assertThat(result).isInstanceOf(OutboundHttpException.class);
    assertThat(((OutboundHttpException) result).getOutboundBody()).isNull();
}

@Test
void bodyIsNullWhenDisabled() {
    ErrorTrackerFeignErrorDecoder decoder =
        new ErrorTrackerFeignErrorDecoder(new ErrorTrackerProperties(), new BodyMasker(new ErrorTrackerProperties()));

    feign.Request feignRequest = feign.Request.create(
        feign.Request.HttpMethod.POST,
        "https://api.x.com/pay",
        java.util.Map.of("Content-Type", java.util.List.of("application/json")),
        "{\"amount\":10}".getBytes(),
        java.nio.charset.StandardCharsets.UTF_8,
        null
    );
    feign.Response response = feign.Response.builder()
        .status(500)
        .request(feignRequest)
        .headers(java.util.Map.of())
        .build();

    Exception result = decoder.decode("SomeClient#pay()", response);
    assertThat(((OutboundHttpException) result).getOutboundBody()).isNull();
}
```

Add `import static org.assertj.core.api.Assertions.assertThat;` if missing.

- [ ] **Step 2: Run to verify failures**

```bash
cd error-tracker-java && mvn test -pl . -Dtest=ErrorTrackerFeignErrorDecoderTest -q
```

Expected: FAIL — constructor mismatch.

- [ ] **Step 3: Update `ErrorTrackerFeignErrorDecoder`**

```java
package io.errortracker;

import feign.Response;
import feign.codec.ErrorDecoder;

import java.util.Collection;
import java.util.Map;

public class ErrorTrackerFeignErrorDecoder implements ErrorDecoder {

    private final ErrorDecoder delegate = new Default();
    private final ErrorTrackerProperties properties;
    private final BodyMasker bodyMasker;

    public ErrorTrackerFeignErrorDecoder(ErrorTrackerProperties properties, BodyMasker bodyMasker) {
        this.properties = properties;
        this.bodyMasker = bodyMasker;
    }

    @Override
    public Exception decode(String methodKey, Response response) {
        String method = response.request().httpMethod().name();
        String url = response.request().url();
        int statusCode = response.status();
        Exception cause = delegate.decode(methodKey, response);

        String capturedBody = null;
        if (properties.isCaptureOutboundHttpBody()) {
            byte[] body = response.request().body();
            String contentType = firstHeader(response.request().headers(), "Content-Type");
            capturedBody = bodyMasker.mask(body, contentType);
        }
        return new OutboundHttpException(method, url, statusCode, cause, capturedBody);
    }

    private String firstHeader(Map<String, Collection<String>> headers, String name) {
        Collection<String> vals = headers.get(name);
        return (vals != null && !vals.isEmpty()) ? vals.iterator().next() : null;
    }
}
```

- [ ] **Step 4: Run Feign tests**

```bash
cd error-tracker-java && mvn test -pl . -Dtest=ErrorTrackerFeignErrorDecoderTest -q
```

Expected: `BUILD SUCCESS`

- [ ] **Step 5: Run full lib suite and confirm filter tests pass now**

```bash
cd error-tracker-java && mvn test -q
```

Expected: `BUILD SUCCESS` — all interceptors now have the correct constructors wired via auto-config.

- [ ] **Step 6: Commit**

```bash
git add error-tracker-java/src/main/java/io/errortracker/ErrorTrackerFeignErrorDecoder.java \
        error-tracker-java/src/test/java/io/errortracker/ErrorTrackerFeignErrorDecoderTest.java
git commit -m "Capture outbound body in Feign error decoder"
```

---

## Chunk 4: Backend — ErrorDocument, LlmService, ErrorIngestionService, dashboard

---

### Task 10: Update `ErrorDocument` and `LlmService`

**Files:**
- Modify: `error-tracker-backend/src/main/java/io/errortracker/backend/domain/ErrorDocument.java`
- Modify: `error-tracker-backend/src/main/java/io/errortracker/backend/service/LlmService.java`
- Modify: `error-tracker-backend/src/main/java/io/errortracker/backend/service/StubLlmService.java`

- [ ] **Step 1: Add fields to `ErrorDocument`**

In `ErrorDocument.java`, add:

```java
private List<String> outboundRequestBodies = new ArrayList<>();
private List<String> inboundRequestBodies  = new ArrayList<>();
private String bodyPatternAnalysis;
```

Add imports: `java.util.ArrayList`, `java.util.Collections`, `java.util.List`.

Add getters/setters:

```java
public List<String> getOutboundRequestBodies() {
    return outboundRequestBodies != null ? outboundRequestBodies : Collections.emptyList();
}
public void setOutboundRequestBodies(List<String> v) { this.outboundRequestBodies = v; }
public List<String> getInboundRequestBodies() {
    return inboundRequestBodies != null ? inboundRequestBodies : Collections.emptyList();
}
public void setInboundRequestBodies(List<String> v) { this.inboundRequestBodies = v; }
public String getBodyPatternAnalysis() { return bodyPatternAnalysis; }
public void setBodyPatternAnalysis(String v) { this.bodyPatternAnalysis = v; }
```

- [ ] **Step 2: Add `analyzeBodyPattern` default method to `LlmService`**

In `LlmService.java`:

```java
default String analyzeBodyPattern(List<String> bodies) {
    return null;
}
```

Add import: `java.util.List`.

- [ ] **Step 3: Override in `StubLlmService`**

In `StubLlmService.java`, add:

```java
@Override
public String analyzeBodyPattern(List<String> bodies) {
    return "Body pattern analysis unavailable — stub LLM active.";
}
```

Add import: `java.util.List`.

- [ ] **Step 4: Run backend tests to confirm nothing broke**

```bash
cd error-tracker-backend && mvn test -q
```

Expected: `BUILD SUCCESS`

- [ ] **Step 5: Commit**

```bash
git add error-tracker-backend/src/main/java/io/errortracker/backend/domain/ErrorDocument.java \
        error-tracker-backend/src/main/java/io/errortracker/backend/service/LlmService.java \
        error-tracker-backend/src/main/java/io/errortracker/backend/service/StubLlmService.java
git commit -m "Add body list fields to ErrorDocument and analyzeBodyPattern to LlmService"
```

---

### Task 11: Create `ErrorTrackerBackendConfig` and update `ErrorIngestionService`

**Files:**
- Create: `error-tracker-backend/src/main/java/io/errortracker/backend/config/ErrorTrackerBackendConfig.java`
- Modify: `error-tracker-backend/src/main/java/io/errortracker/backend/service/ErrorIngestionService.java`
- Modify: `error-tracker-backend/src/test/java/io/errortracker/backend/service/ErrorIngestionServiceTest.java`

- [ ] **Step 1: Write new failing tests for body ingestion**

In `ErrorIngestionServiceTest.java`, add at the top:

```java
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.core.task.SyncTaskExecutor;
import java.util.List;
import java.util.Map;
```

Update the service field declaration (the existing `service` field must be updated to the new 4-arg constructor — existing tests will break until the constructor is updated):

```java
MongoTemplate mongoTemplate = mock(MongoTemplate.class);
SyncTaskExecutor taskExecutor = new SyncTaskExecutor();
ErrorIngestionService service = new ErrorIngestionService(repo, llm, mongoTemplate, taskExecutor);
```

Add new test methods:

```java
@Test
void appendsOutboundBodyToNewDocument() {
    when(repo.findByProjectIdAndTopClassAndTopMethodAndTopLine(any(), any(), any(), anyInt()))
        .thenReturn(Optional.empty());
    when(repo.save(any())).thenAnswer(i -> {
        ErrorDocument d = i.getArgument(0);
        d.setId("doc-1");
        return d;
    });
    when(llm.analyze(any())).thenReturn("analysis");

    ErrorDocument result = service.ingest("p1", buildPayloadWithBody("{\"amount\":50}", null));

    assertThat(result.getOutboundRequestBodies()).containsExactly("{\"amount\":50}");
}

@Test
void appendsInboundBodyToNewDocument() {
    when(repo.findByProjectIdAndTopClassAndTopMethodAndTopLine(any(), any(), any(), anyInt()))
        .thenReturn(Optional.empty());
    when(repo.save(any())).thenAnswer(i -> {
        ErrorDocument d = i.getArgument(0);
        d.setId("doc-1");
        return d;
    });
    when(llm.analyze(any())).thenReturn("analysis");

    ErrorDocument result = service.ingest("p1", buildPayloadWithBody(null, "{\"user\":\"alice\"}"));

    assertThat(result.getInboundRequestBodies()).containsExactly("{\"user\":\"alice\"}");
}

@Test
void callsAtomicPushOnUpdateWhenOutboundBodyPresent() {
    ErrorDocument existing = existingDoc("doc-1");
    when(repo.findByProjectIdAndTopClassAndTopMethodAndTopLine(any(), any(), any(), anyInt()))
        .thenReturn(Optional.of(existing));
    when(repo.save(any())).thenAnswer(i -> i.getArgument(0));
    when(repo.findById("doc-1")).thenReturn(Optional.of(existing));

    service.ingest("p1", buildPayloadWithBody("{\"x\":1}", null));

    verify(mongoTemplate).updateFirst(any(Query.class), any(Update.class), eq(ErrorDocument.class));
}

@Test
void doesNotCallAtomicPushWhenNoBody() {
    ErrorDocument existing = existingDoc("doc-1");
    when(repo.findByProjectIdAndTopClassAndTopMethodAndTopLine(any(), any(), any(), anyInt()))
        .thenReturn(Optional.of(existing));
    when(repo.save(any())).thenAnswer(i -> i.getArgument(0));

    service.ingest("p1", buildPayload()); // no body in payload

    verify(mongoTemplate, never()).updateFirst(any(), any(), eq(ErrorDocument.class));
}

@Test
void triggersBodyPatternAnalysisWhenListReachesTwoEntries() {
    ErrorDocument existing = existingDoc("doc-1");
    existing.getOutboundRequestBodies().add("{\"first\":1}"); // already has 1
    ErrorDocument refreshed = existingDoc("doc-1");
    refreshed.getOutboundRequestBodies().add("{\"first\":1}");
    refreshed.getOutboundRequestBodies().add("{\"second\":2}"); // 2 after push

    when(repo.findByProjectIdAndTopClassAndTopMethodAndTopLine(any(), any(), any(), anyInt()))
        .thenReturn(Optional.of(existing));
    when(repo.save(any())).thenAnswer(i -> i.getArgument(0));
    when(repo.findById("doc-1")).thenReturn(Optional.of(refreshed));

    service.ingest("p1", buildPayloadWithBody("{\"second\":2}", null));

    verify(mongoTemplate, atLeastOnce()).updateFirst(
        any(Query.class),
        argThat(u -> u.toString().contains("bodyPatternAnalysis")),
        eq(ErrorDocument.class)
    );
}

private ErrorDocument existingDoc(String id) {
    ErrorDocument d = new ErrorDocument();
    d.setId(id);
    d.setCount(1);
    d.setProjectId("p1");
    d.setTopClass("com.Foo");
    d.setTopMethod("bar");
    d.setTopLine(42);
    d.setFirstSeenAt(java.time.Instant.now());
    d.setLastSeenAt(java.time.Instant.now());
    return d;
}

private Map<String, Object> buildPayloadWithBody(String outboundBody, String inboundBody) {
    java.util.HashMap<String, Object> map = new java.util.HashMap<>(buildPayload());
    java.util.HashMap<String, Object> request = new java.util.HashMap<>();
    if (outboundBody != null) request.put("outboundBody", outboundBody);
    if (inboundBody  != null) request.put("inboundBody",  inboundBody);
    map.put("request", request);
    return map;
}
```

Add `import static org.mockito.ArgumentMatchers.*; import static org.mockito.Mockito.*;` if missing. Add `import org.mockito.ArgumentMatchers.argThat;` for the `argThat` assertion.

- [ ] **Step 2: Run to verify failures**

```bash
cd error-tracker-backend && mvn test -pl . -Dtest=ErrorIngestionServiceTest -q
```

Expected: FAIL — constructor mismatch (2-arg vs 4-arg).

- [ ] **Step 3: Create `ErrorTrackerBackendConfig`**

```java
package io.errortracker.backend.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.TaskExecutor;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

@Configuration
public class ErrorTrackerBackendConfig {

    @Bean
    public TaskExecutor errorTrackerTaskExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(5);
        executor.setThreadNamePrefix("error-tracker-llm-");
        executor.initialize();
        return executor;
    }
}
```

- [ ] **Step 4: Update `ErrorIngestionService`**

Replace the class with the full updated version:

```java
package io.errortracker.backend.service;

import io.errortracker.backend.domain.ErrorDocument;
import io.errortracker.backend.repository.ErrorDocumentRepository;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
public class ErrorIngestionService {

    private static final int BODY_WINDOW_SIZE = 5;
    private static final Duration RECENT_WINDOW = Duration.ofMinutes(5);

    private final ErrorDocumentRepository repo;
    private final LlmService llmService;
    private final MongoTemplate mongoTemplate;
    private final TaskExecutor taskExecutor;

    public ErrorIngestionService(
            ErrorDocumentRepository repo,
            LlmService llmService,
            MongoTemplate mongoTemplate,
            @Qualifier("errorTrackerTaskExecutor") TaskExecutor taskExecutor) {
        this.repo = repo;
        this.llmService = llmService;
        this.mongoTemplate = mongoTemplate;
        this.taskExecutor = taskExecutor;
    }

    private void updateRecentHits(ErrorDocument doc) {
        Instant now = Instant.now();
        if (doc.getRecentWindowStart() == null
                || Duration.between(doc.getRecentWindowStart(), now).compareTo(RECENT_WINDOW) > 0) {
            doc.setRecentWindowStart(now);
            doc.setRecentHits(1);
        } else {
            doc.setRecentHits(doc.getRecentHits() + 1);
        }
    }

    public ErrorDocument ingest(String projectId, Map<String, Object> payload) {
        String topClass  = (String) payload.get("topClass");
        String topMethod = (String) payload.get("topMethod");
        int    topLine   = ((Number) payload.get("topLine")).intValue();

        // extract bodies from request sub-map
        Map<String, Object> requestMap = (Map<String, Object>) payload.get("request");
        String outboundBody = requestMap != null ? (String) requestMap.get("outboundBody") : null;
        String inboundBody  = requestMap != null ? (String) requestMap.get("inboundBody")  : null;

        Optional<ErrorDocument> existing = repo.findByProjectIdAndTopClassAndTopMethodAndTopLine(
                projectId, topClass, topMethod, topLine);

        if (existing.isPresent()) {
            ErrorDocument doc = existing.get();
            doc.setCount(doc.getCount() + 1);
            doc.setLastSeenAt(Instant.now());
            updateRecentHits(doc);
            if (payload.containsKey("request")) {
                doc.setRequest((Map<String, Object>) payload.get("request"));
            }
            repo.save(doc);

            // atomic push to maintain sliding window
            if (outboundBody != null) {
                mongoTemplate.updateFirst(
                    Query.query(Criteria.where("_id").is(doc.getId())),
                    new Update().push("outboundRequestBodies").slice(-BODY_WINDOW_SIZE).each(outboundBody),
                    ErrorDocument.class
                );
            }
            if (inboundBody != null) {
                mongoTemplate.updateFirst(
                    Query.query(Criteria.where("_id").is(doc.getId())),
                    new Update().push("inboundRequestBodies").slice(-BODY_WINDOW_SIZE).each(inboundBody),
                    ErrorDocument.class
                );
            }

            // trigger async pattern analysis if enough bodies accumulated
            if (outboundBody != null || inboundBody != null) {
                triggerBodyPatternAnalysisIfNeeded(doc.getId(), doc);
            }

            return doc;
        }

        // new document
        ErrorDocument doc = new ErrorDocument();
        doc.setProjectId(projectId);
        doc.setExceptionClass((String) payload.get("exceptionClass"));
        doc.setMessage((String) payload.get("message"));
        doc.setStacktrace((String) payload.get("stacktrace"));
        doc.setTopClass(topClass);
        doc.setTopMethod(topMethod);
        doc.setTopLine(topLine);
        doc.setFirstSeenAt(Instant.now());
        doc.setLastSeenAt(Instant.now());
        doc.setRecentHits(1);
        doc.setRecentWindowStart(Instant.now());

        if (payload.containsKey("request")) {
            doc.setRequest((Map<String, Object>) payload.get("request"));
        }
        if (payload.containsKey("jvm")) {
            doc.setJvm((Map<String, Object>) payload.get("jvm"));
        }
        if (outboundBody != null) doc.getOutboundRequestBodies().add(outboundBody);
        if (inboundBody  != null) doc.getInboundRequestBodies().add(inboundBody);

        ErrorDocument saved = repo.save(doc);
        String analysis = llmService.analyze(saved);
        saved.setAnalysis(analysis);
        return repo.save(saved);
    }

    private void triggerBodyPatternAnalysisIfNeeded(String docId, ErrorDocument fallback) {
        ErrorDocument refreshed = repo.findById(docId).orElse(fallback);
        if (refreshed == null) return;

        int outSize = refreshed.getOutboundRequestBodies().size();
        int inSize  = refreshed.getInboundRequestBodies().size();

        if (outSize >= 2 || inSize >= 2) {
            List<String> bodies = outSize >= inSize
                ? refreshed.getOutboundRequestBodies()
                : refreshed.getInboundRequestBodies();
            taskExecutor.execute(() -> {
                String analysis = llmService.analyzeBodyPattern(bodies);
                mongoTemplate.updateFirst(
                    Query.query(Criteria.where("_id").is(docId)),
                    Update.update("bodyPatternAnalysis", analysis),
                    ErrorDocument.class
                );
            });
        }
    }
}
```

- [ ] **Step 5: Run ingestion tests**

```bash
cd error-tracker-backend && mvn test -pl . -Dtest=ErrorIngestionServiceTest -q
```

Expected: `BUILD SUCCESS`

- [ ] **Step 6: Run full backend suite**

```bash
cd error-tracker-backend && mvn test -q
```

Expected: `BUILD SUCCESS`

- [ ] **Step 7: Commit**

```bash
git add error-tracker-backend/src/main/java/io/errortracker/backend/config/ErrorTrackerBackendConfig.java \
        error-tracker-backend/src/main/java/io/errortracker/backend/service/ErrorIngestionService.java \
        error-tracker-backend/src/test/java/io/errortracker/backend/service/ErrorIngestionServiceTest.java
git commit -m "Add body sliding window and pattern analysis trigger to ErrorIngestionService"
```

---

### Task 12: Add `analyzeBodyPattern` test to `StubLlmService`

**Files:**
- Create: `error-tracker-backend/src/test/java/io/errortracker/backend/service/StubLlmServiceTest.java`

- [ ] **Step 1: Write test**

```java
package io.errortracker.backend.service;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.assertj.core.api.Assertions.assertThat;

class StubLlmServiceTest {

    StubLlmService stub = new StubLlmService();

    @Test
    void analyzeBodyPatternReturnsNonEmptyString() {
        String result = stub.analyzeBodyPattern(List.of("{\"amount\":10}", "{\"amount\":20}"));
        assertThat(result).isNotNull().isNotEmpty();
    }
}
```

- [ ] **Step 2: Run**

```bash
cd error-tracker-backend && mvn test -pl . -Dtest=StubLlmServiceTest -q
```

Expected: `BUILD SUCCESS`

- [ ] **Step 3: Commit**

```bash
git add error-tracker-backend/src/test/java/io/errortracker/backend/service/StubLlmServiceTest.java
git commit -m "Add StubLlmServiceTest for analyzeBodyPattern"
```

---

### Task 13: Update `error-detail.html` to display bodies

**Files:**
- Modify: `error-tracker-backend/src/main/resources/templates/error-detail.html`

- [ ] **Step 1: Add inbound bodies section**

In `error-detail.html`, locate the inbound meta-grid div (line ~79-88). After the closing `</div>` of the `meta-grid`, and **before** the `<div th:if="${error.request.get('outboundUrl') != null}">` block, insert:

```html
<!-- Inbound Request Bodies -->
<div th:if="${not #lists.isEmpty(error.inboundRequestBodies)}" style="margin-top:12px;">
    <p class="section-title">Inbound Request Bodies</p>
    <div th:each="body, stat : ${error.inboundRequestBodies}" style="margin-bottom:8px;">
        <div style="font-size:11px;color:#999;margin-bottom:2px;"
             th:text="'Body ' + ${stat.index + 1} + ' of ' + ${stat.size}"></div>
        <pre style="background:#fafafa;border-left:3px solid #2a7a1a;padding:8px 12px;border-radius:0 4px 4px 0;font-size:12px;margin:0;"
             th:text="${body}"></pre>
    </div>
</div>
```

- [ ] **Step 2: Add outbound bodies and pattern analysis section**

Inside the existing `<div th:if="${error.request.get('outboundUrl') != null}">` block, after the closing `</div>` of the outbound meta-grid, insert:

```html
<!-- Outbound Request Bodies -->
<div th:if="${not #lists.isEmpty(error.outboundRequestBodies)}" style="margin-top:12px;">
    <p class="section-title">Outbound Request Bodies</p>
    <div th:each="body, stat : ${error.outboundRequestBodies}" style="margin-bottom:8px;">
        <div style="font-size:11px;color:#999;margin-bottom:2px;"
             th:text="'Body ' + ${stat.index + 1} + ' of ' + ${stat.size}"></div>
        <pre style="background:#fafafa;border-left:3px solid #1a56db;padding:8px 12px;border-radius:0 4px 4px 0;font-size:12px;margin:0;"
             th:text="${body}"></pre>
    </div>
</div>

<!-- Body Pattern Analysis -->
<div th:if="${error.bodyPatternAnalysis != null}" style="margin-top:12px;">
    <p class="section-title">Body Pattern Analysis</p>
    <div class="analysis-box" style="border-left-color:#1a7f3c;"
         th:text="${error.bodyPatternAnalysis}"></div>
</div>
```

- [ ] **Step 3: Run backend tests**

```bash
cd error-tracker-backend && mvn test -q
```

Expected: `BUILD SUCCESS`

- [ ] **Step 4: Commit**

```bash
git add error-tracker-backend/src/main/resources/templates/error-detail.html
git commit -m "Display inbound/outbound bodies and pattern analysis in error detail page"
```

---

## Final verification

- [ ] **Run all tests across both modules**

```bash
cd error-tracker-java && mvn test -q && cd ../error-tracker-backend && mvn test -q
```

Expected: both `BUILD SUCCESS`

- [ ] **Final commit tag**

```bash
git tag -a v-body-capture -m "Body capture feature complete"
```

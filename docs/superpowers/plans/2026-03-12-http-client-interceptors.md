# HTTP Client Interceptors Implementation Plan

> **For agentic workers:** REQUIRED: Use superpowers:subagent-driven-development (if subagents available) or superpowers:executing-plans to implement this plan. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Automatically enrich outbound HTTP call failures with URL and method for RestTemplate, WebClient, and Feign — zero config required from the user's app.

**Architecture:** A custom `OutboundHttpException` wraps the original exception with an enriched message. Three independent interceptors (one per HTTP client) catch failures and rethrow this wrapper. `ErrorPayload.from()` unwraps it to show the real exception on the dashboard. All interceptors are auto-configured with `@ConditionalOnClass` + `@ConditionalOnProperty`.

**Tech Stack:** Java 17, Spring Boot 3.2, JUnit 5, AssertJ, Mockito, WireMock 3.x

**Spec:** `docs/superpowers/specs/2026-03-12-http-client-interceptors-design.md`

---

## File Map

| Action | File | Responsibility |
|--------|------|----------------|
| Create | `src/main/java/io/errortracker/OutboundHttpException.java` | Custom exception with url, httpMethod, statusCode fields |
| Modify | `src/main/java/io/errortracker/ErrorPayload.java` | Unwrap OutboundHttpException in `from()` |
| Create | `src/main/java/io/errortracker/ErrorTrackerRestTemplateInterceptor.java` | RestTemplate interceptor |
| Create | `src/main/java/io/errortracker/ErrorTrackerWebClientFilter.java` | WebClient filter |
| Create | `src/main/java/io/errortracker/ErrorTrackerFeignErrorDecoder.java` | Feign ErrorDecoder |
| Modify | `src/main/java/io/errortracker/ErrorTrackerAutoConfiguration.java` | Add HttpInterceptionConfiguration inner class |
| Modify | `pom.xml` | Add optional deps: spring-webflux, feign-core, WireMock (test) |
| Create | `src/test/java/io/errortracker/OutboundHttpExceptionTest.java` | Unit tests for the exception class |
| Create | `src/test/java/io/errortracker/ErrorPayloadOutboundUnwrapTest.java` | Unit tests for ErrorPayload unwrapping |
| Create | `src/test/java/io/errortracker/ErrorTrackerRestTemplateInterceptorTest.java` | Unit + integration tests for RestTemplate |
| Create | `src/test/java/io/errortracker/ErrorTrackerWebClientFilterTest.java` | Integration tests for WebClient |
| Create | `src/test/java/io/errortracker/ErrorTrackerFeignErrorDecoderTest.java` | Unit + integration tests for Feign |

All files are in `error-tracker-java/` — paths above are relative to that module root.

---

## Chunk 1: Foundation — OutboundHttpException + ErrorPayload unwrapping

### Task 1: Add dependencies and encoding to pom.xml

**Files:**
- Modify: `error-tracker-java/pom.xml`

- [ ] **Step 1: Add UTF-8 encoding and new dependencies**

In `<properties>`, add:
```xml
<project.build.sourceEncoding>UTF-8</project.build.sourceEncoding>
```

In `<dependencies>`, add (note: `spring-web` is already present via `spring-webmvc` — do NOT add it again):

```xml
<!-- Optional: WebClient support -->
<dependency>
    <groupId>org.springframework</groupId>
    <artifactId>spring-webflux</artifactId>
    <optional>true</optional>
</dependency>

<!-- Optional: Feign support -->
<dependency>
    <groupId>io.github.openfeign</groupId>
    <artifactId>feign-core</artifactId>
    <version>13.1</version>
    <optional>true</optional>
</dependency>

<!-- Test: WireMock for HTTP server simulation (WireMock 3.x / Spring Boot 3.x compatible) -->
<dependency>
    <groupId>org.wiremock</groupId>
    <artifactId>wiremock-standalone</artifactId>
    <version>3.3.1</version>
    <scope>test</scope>
</dependency>

<!-- Test: Reactor test support for WebClient -->
<dependency>
    <groupId>io.projectreactor</groupId>
    <artifactId>reactor-test</artifactId>
    <scope>test</scope>
</dependency>
```

- [ ] **Step 2: Verify compilation**

```bash
cd error-tracker-java && mvn compile -q
```

Expected: BUILD SUCCESS

- [ ] **Step 3: Commit**

```bash
git add error-tracker-java/pom.xml
git commit -m "Add optional deps for WebClient, Feign interceptors and WireMock"
```

---

### Task 2: Create OutboundHttpException

**Files:**
- Create: `error-tracker-java/src/main/java/io/errortracker/OutboundHttpException.java`
- Create: `error-tracker-java/src/test/java/io/errortracker/OutboundHttpExceptionTest.java`

- [ ] **Step 1: Write the failing tests**

Create `src/test/java/io/errortracker/OutboundHttpExceptionTest.java`:

```java
package io.errortracker;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class OutboundHttpExceptionTest {

    @Test
    void storesUrlMethodAndNullStatusForNetworkError() {
        RuntimeException cause = new RuntimeException("connection refused");
        OutboundHttpException ex = new OutboundHttpException("GET", "https://api.example.com/users", null, cause);

        assertThat(ex.getUrl()).isEqualTo("https://api.example.com/users");
        assertThat(ex.getHttpMethod()).isEqualTo("GET");
        assertThat(ex.getStatusCode()).isNull();
        assertThat(ex.getCause()).isSameAs(cause);
    }

    @Test
    void storesStatusCodeForHttpError() {
        RuntimeException cause = new RuntimeException("503");
        OutboundHttpException ex = new OutboundHttpException("POST", "https://api.example.com/charge", 503, cause);

        assertThat(ex.getStatusCode()).isEqualTo(503);
    }

    @Test
    void messageContainsMethodAndUrl() {
        OutboundHttpException ex = new OutboundHttpException("POST", "https://api.payment.io/v1/charges", 402, new RuntimeException("fail"));

        assertThat(ex.getMessage()).contains("POST").contains("https://api.payment.io/v1/charges");
    }
}
```

- [ ] **Step 2: Run tests to verify they fail**

```bash
cd error-tracker-java && mvn test -Dtest=OutboundHttpExceptionTest -q
```

Expected: FAIL — `OutboundHttpException` does not exist yet

- [ ] **Step 3: Create OutboundHttpException**

Create `src/main/java/io/errortracker/OutboundHttpException.java`:

```java
package io.errortracker;

public class OutboundHttpException extends RuntimeException {

    private final String url;
    private final String httpMethod;
    private final Integer statusCode;

    public OutboundHttpException(String httpMethod, String url, Integer statusCode, Throwable cause) {
        super("HTTP call failed - " + httpMethod + " " + url, cause);
        this.url = url;
        this.httpMethod = httpMethod;
        this.statusCode = statusCode;
    }

    public String getUrl() { return url; }
    public String getHttpMethod() { return httpMethod; }
    public Integer getStatusCode() { return statusCode; }
}
```

Note: uses ASCII hyphen `-` instead of em-dash to avoid encoding issues.

- [ ] **Step 4: Run tests to verify they pass**

```bash
cd error-tracker-java && mvn test -Dtest=OutboundHttpExceptionTest -q
```

Expected: BUILD SUCCESS

- [ ] **Step 5: Commit**

```bash
git add error-tracker-java/src/main/java/io/errortracker/OutboundHttpException.java \
        error-tracker-java/src/test/java/io/errortracker/OutboundHttpExceptionTest.java
git commit -m "Add OutboundHttpException"
```

---

### Task 3: Update ErrorPayload.from() to unwrap OutboundHttpException

**Files:**
- Modify: `error-tracker-java/src/main/java/io/errortracker/ErrorPayload.java`
- Create: `error-tracker-java/src/test/java/io/errortracker/ErrorPayloadOutboundUnwrapTest.java`

- [ ] **Step 1: Write the failing tests**

Create `src/test/java/io/errortracker/ErrorPayloadOutboundUnwrapTest.java`:

```java
package io.errortracker;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class ErrorPayloadOutboundUnwrapTest {

    @Test
    void unwrapsCauseExceptionClassNotWrapper() {
        // Before the fix: exceptionClass would be "io.errortracker.OutboundHttpException"
        // After the fix: must be the cause's class
        RuntimeException cause = new IllegalStateException("db timeout");
        OutboundHttpException wrapper = new OutboundHttpException("GET", "https://api.example.com", null, cause);

        ErrorPayload payload = ErrorPayload.from(wrapper);

        assertThat(payload.getExceptionClass())
            .isEqualTo("java.lang.IllegalStateException") // cause class, not wrapper
            .doesNotContain("OutboundHttpException");
    }

    @Test
    void messageContainsUrlFromWrapper() {
        // Before the fix: message would be the cause's message ("timeout")
        // After the fix: message is the wrapper's enriched message containing the URL
        RuntimeException cause = new RuntimeException("timeout");
        OutboundHttpException wrapper = new OutboundHttpException("POST", "https://api.payment.io/charge", 503, cause);

        ErrorPayload payload = ErrorPayload.from(wrapper);

        assertThat(payload.getMessage())
            .contains("https://api.payment.io/charge") // URL from wrapper
            .doesNotContain("timeout");                // not the raw cause message
    }

    @Test
    void topClassPointsToCauseNotWrapper() {
        RuntimeException cause = new RuntimeException("fail");
        OutboundHttpException wrapper = new OutboundHttpException("GET", "https://api.example.com", null, cause);

        ErrorPayload payload = ErrorPayload.from(wrapper);

        assertThat(payload.getTopClass()).doesNotContain("OutboundHttpException");
    }

    @Test
    void fallsBackToWrapperStackTraceWhenCauseHasEmptyStackTrace() {
        RuntimeException cause = new RuntimeException("no stack") {
            @Override
            public synchronized Throwable fillInStackTrace() { return this; }
        };
        OutboundHttpException wrapper = new OutboundHttpException("GET", "https://api.example.com", null, cause);

        ErrorPayload payload = ErrorPayload.from(wrapper);

        // topClass must not be null — falls back to wrapper's stack trace
        assertThat(payload.getTopClass()).isNotNull();
    }

    @Test
    void regularExceptionNotAffected() {
        RuntimeException ex = new RuntimeException("normal error");

        ErrorPayload payload = ErrorPayload.from(ex);

        assertThat(payload.getExceptionClass()).isEqualTo("java.lang.RuntimeException");
        assertThat(payload.getMessage()).isEqualTo("normal error");
    }
}
```

- [ ] **Step 2: Run tests to verify they fail**

```bash
cd error-tracker-java && mvn test -Dtest=ErrorPayloadOutboundUnwrapTest -q
```

Expected: FAIL — `unwrapsCauseExceptionClassNotWrapper` and `messageContainsUrlFromWrapper` and `topClassPointsToCauseNotWrapper` must fail (current `from()` uses the wrapper class/message directly)

- [ ] **Step 3: Update ErrorPayload.from()**

In `src/main/java/io/errortracker/ErrorPayload.java`, replace the `from()` method with:

```java
public static ErrorPayload from(Throwable ex) {
    ErrorPayload payload = new ErrorPayload();
    payload.timestamp = Instant.now();
    payload.jvm = JvmContext.capture();
    payload.stacktrace = toStacktraceString(ex);

    if (ex instanceof OutboundHttpException outbound) {
        Throwable cause = outbound.getCause();
        payload.exceptionClass = (cause != null) ? cause.getClass().getName() : outbound.getClass().getName();
        payload.message = outbound.getMessage(); // enriched message containing URL

        StackTraceElement[] causeStack = (cause != null) ? cause.getStackTrace() : null;
        StackTraceElement[] stackToUse = (causeStack != null && causeStack.length > 0)
            ? causeStack
            : outbound.getStackTrace();

        if (stackToUse != null && stackToUse.length > 0) {
            payload.topClass = stackToUse[0].getClassName();
            payload.topMethod = stackToUse[0].getMethodName();
            payload.topLine = stackToUse[0].getLineNumber();
        }
    } else {
        payload.exceptionClass = ex.getClass().getName();
        payload.message = ex.getMessage();

        StackTraceElement[] elements = ex.getStackTrace();
        if (elements.length > 0) {
            payload.topClass = elements[0].getClassName();
            payload.topMethod = elements[0].getMethodName();
            payload.topLine = elements[0].getLineNumber();
        }
    }

    return payload;
}
```

- [ ] **Step 4: Run all tests**

```bash
cd error-tracker-java && mvn test -q
```

Expected: BUILD SUCCESS — all existing tests plus new ones pass

- [ ] **Step 5: Commit**

```bash
git add error-tracker-java/src/main/java/io/errortracker/ErrorPayload.java \
        error-tracker-java/src/test/java/io/errortracker/ErrorPayloadOutboundUnwrapTest.java
git commit -m "Update ErrorPayload.from() to unwrap OutboundHttpException"
```

---

## Chunk 2: RestTemplate Interceptor

### Task 4: RestTemplate interceptor — unit tests + implementation

**Files:**
- Create: `error-tracker-java/src/main/java/io/errortracker/ErrorTrackerRestTemplateInterceptor.java`
- Create: `error-tracker-java/src/test/java/io/errortracker/ErrorTrackerRestTemplateInterceptorTest.java`

- [ ] **Step 1: Write failing unit tests**

Create `src/test/java/io/errortracker/ErrorTrackerRestTemplateInterceptorTest.java`:

```java
package io.errortracker;

import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.URI;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ErrorTrackerRestTemplateInterceptorTest {

    private final ErrorTrackerRestTemplateInterceptor interceptor = new ErrorTrackerRestTemplateInterceptor();

    @Test
    void wrapsIOExceptionWithUrlAndMethod() throws Exception {
        HttpRequest request = mockRequest("GET", "https://api.example.com/users");
        ClientHttpRequestExecution execution = mock(ClientHttpRequestExecution.class);
        when(execution.execute(any(), any())).thenThrow(new IOException("connection refused"));

        assertThatThrownBy(() -> interceptor.intercept(request, new byte[0], execution))
            .isInstanceOf(OutboundHttpException.class)
            .hasMessageContaining("GET")
            .hasMessageContaining("https://api.example.com/users")
            .hasCauseInstanceOf(IOException.class);
    }

    @Test
    void wrapsHttpStatusCodeExceptionWithStatusCode() throws Exception {
        HttpRequest request = mockRequest("POST", "https://api.example.com/charge");
        ClientHttpRequestExecution execution = mock(ClientHttpRequestExecution.class);
        when(execution.execute(any(), any())).thenThrow(
            HttpClientErrorException.create(HttpStatus.NOT_FOUND, "Not Found", null, null, null));

        assertThatThrownBy(() -> interceptor.intercept(request, new byte[0], execution))
            .isInstanceOf(OutboundHttpException.class)
            .satisfies(ex -> assertThat(((OutboundHttpException) ex).getStatusCode()).isEqualTo(404));
    }

    @Test
    void doesNotWrapSuccessfulResponse() throws Exception {
        HttpRequest request = mockRequest("GET", "https://api.example.com/ok");
        ClientHttpRequestExecution execution = mock(ClientHttpRequestExecution.class);
        ClientHttpResponse response = mock(ClientHttpResponse.class);
        when(execution.execute(any(), any())).thenReturn(response);

        ClientHttpResponse result = interceptor.intercept(request, new byte[0], execution);
        assertThat(result).isSameAs(response);
    }

    private HttpRequest mockRequest(String method, String url) {
        HttpRequest request = mock(HttpRequest.class);
        when(request.getMethod()).thenReturn(HttpMethod.valueOf(method));
        when(request.getURI()).thenReturn(URI.create(url));
        return request;
    }

    @Nested
    class IntegrationTest {

        @RegisterExtension
        static WireMockExtension wm = WireMockExtension.newInstance()
            .options(wireMockConfig().dynamicPort())
            .build();

        @Test
        void capturesRealHttpErrorFromWireMock() {
            wm.stubFor(get("/fail").willReturn(aResponse().withStatus(503)));

            RestTemplate restTemplate = new RestTemplateBuilder()
                .additionalInterceptors(new ErrorTrackerRestTemplateInterceptor())
                .build();

            assertThatThrownBy(() -> restTemplate.getForObject(wm.baseUrl() + "/fail", String.class))
                .isInstanceOf(OutboundHttpException.class)
                .satisfies(ex -> {
                    OutboundHttpException ohe = (OutboundHttpException) ex;
                    assertThat(ohe.getStatusCode()).isEqualTo(503);
                    assertThat(ohe.getHttpMethod()).isEqualTo("GET");
                    assertThat(ohe.getUrl()).contains("/fail");
                });
        }

        @Test
        void capturesNetworkErrorWhenServerIsDown() throws Exception {
            // Find a free port dynamically, then close it — nothing will be listening there
            int freePort;
            try (ServerSocket s = new ServerSocket(0)) {
                freePort = s.getLocalPort();
            }

            RestTemplate restTemplate = new RestTemplateBuilder()
                .additionalInterceptors(new ErrorTrackerRestTemplateInterceptor())
                .build();

            final int port = freePort;
            assertThatThrownBy(() -> restTemplate.getForObject("http://localhost:" + port + "/test", String.class))
                .isInstanceOf(OutboundHttpException.class)
                .satisfies(ex -> assertThat(((OutboundHttpException) ex).getStatusCode()).isNull());
        }
    }
}
```

- [ ] **Step 2: Run unit tests to verify they fail**

```bash
cd error-tracker-java && mvn test -Dtest=ErrorTrackerRestTemplateInterceptorTest -q
```

Expected: FAIL — `ErrorTrackerRestTemplateInterceptor` does not exist yet

- [ ] **Step 3: Implement the interceptor**

Create `src/main/java/io/errortracker/ErrorTrackerRestTemplateInterceptor.java`:

```java
package io.errortracker;

import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.web.client.HttpStatusCodeException;

import java.io.IOException;

public class ErrorTrackerRestTemplateInterceptor implements ClientHttpRequestInterceptor {

    @Override
    public ClientHttpResponse intercept(HttpRequest request, byte[] body, ClientHttpRequestExecution execution)
            throws IOException {
        String method = request.getMethod().name();
        String url = request.getURI().toString();
        try {
            return execution.execute(request, body);
        } catch (HttpStatusCodeException ex) {
            throw new OutboundHttpException(method, url, ex.getStatusCode().value(), ex);
        } catch (IOException ex) {
            throw new OutboundHttpException(method, url, null, ex);
        }
    }
}
```

- [ ] **Step 4: Run all tests to verify they pass**

```bash
cd error-tracker-java && mvn test -Dtest=ErrorTrackerRestTemplateInterceptorTest -q
```

Expected: BUILD SUCCESS

- [ ] **Step 5: Commit**

```bash
git add error-tracker-java/src/main/java/io/errortracker/ErrorTrackerRestTemplateInterceptor.java \
        error-tracker-java/src/test/java/io/errortracker/ErrorTrackerRestTemplateInterceptorTest.java
git commit -m "Add ErrorTrackerRestTemplateInterceptor with unit and integration tests"
```

---

## Chunk 3: WebClient Filter

### Task 5: WebClient filter — implementation + integration tests

**Files:**
- Create: `error-tracker-java/src/main/java/io/errortracker/ErrorTrackerWebClientFilter.java`
- Create: `error-tracker-java/src/test/java/io/errortracker/ErrorTrackerWebClientFilterTest.java`

- [ ] **Step 1: Write failing integration tests**

Create `src/test/java/io/errortracker/ErrorTrackerWebClientFilterTest.java`:

```java
package io.errortracker;

import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.test.StepVerifier;

import java.net.ServerSocket;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;

class ErrorTrackerWebClientFilterTest {

    @RegisterExtension
    static WireMockExtension wm = WireMockExtension.newInstance()
        .options(wireMockConfig().dynamicPort())
        .build();

    @Test
    void wrapsHttpErrorWithUrlAndStatusCode() {
        wm.stubFor(get("/fail").willReturn(aResponse().withStatus(503)));

        WebClient client = WebClient.builder()
            .filter(new ErrorTrackerWebClientFilter())
            .build();

        StepVerifier.create(
            client.get()
                .uri(wm.baseUrl() + "/fail")
                .retrieve()
                .bodyToMono(String.class)
        )
        .expectErrorSatisfies(ex -> {
            assertThat(ex).isInstanceOf(OutboundHttpException.class);
            OutboundHttpException ohe = (OutboundHttpException) ex;
            assertThat(ohe.getStatusCode()).isEqualTo(503);
            assertThat(ohe.getHttpMethod()).isEqualTo("GET");
            assertThat(ohe.getUrl()).contains("/fail");
        })
        .verify();
    }

    @Test
    void wrapsNetworkErrorWithNullStatusCode() throws Exception {
        int freePort;
        try (ServerSocket s = new ServerSocket(0)) {
            freePort = s.getLocalPort();
        }

        WebClient client = WebClient.builder()
            .filter(new ErrorTrackerWebClientFilter())
            .build();

        final int port = freePort;
        StepVerifier.create(
            client.get()
                .uri("http://localhost:" + port + "/test")
                .retrieve()
                .bodyToMono(String.class)
        )
        .expectErrorSatisfies(ex -> {
            assertThat(ex).isInstanceOf(OutboundHttpException.class);
            assertThat(((OutboundHttpException) ex).getStatusCode()).isNull();
        })
        .verify();
    }
}
```

- [ ] **Step 2: Run tests to verify they fail**

```bash
cd error-tracker-java && mvn test -Dtest=ErrorTrackerWebClientFilterTest -q
```

Expected: FAIL — `ErrorTrackerWebClientFilter` does not exist yet

- [ ] **Step 3: Implement the WebClient filter**

Create `src/main/java/io/errortracker/ErrorTrackerWebClientFilter.java`:

```java
package io.errortracker;

import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.ExchangeFilterFunction;
import org.springframework.web.reactive.function.client.ExchangeFunction;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.Exceptions;
import reactor.core.publisher.Mono;

public class ErrorTrackerWebClientFilter implements ExchangeFilterFunction {

    @Override
    public Mono<ClientResponse> filter(ClientRequest request, ExchangeFunction next) {
        String method = request.method().name();
        String url = request.url().toString();

        return next.exchange(request)
            .onErrorMap(
                e -> !Exceptions.isCancel(e),
                e -> {
                    Integer statusCode = (e instanceof WebClientResponseException wcre)
                        ? wcre.getStatusCode().value()
                        : null;
                    return new OutboundHttpException(method, url, statusCode, e);
                }
            );
    }
}
```

- [ ] **Step 4: Run tests to verify they pass**

```bash
cd error-tracker-java && mvn test -Dtest=ErrorTrackerWebClientFilterTest -q
```

Expected: BUILD SUCCESS

- [ ] **Step 5: Commit**

```bash
git add error-tracker-java/src/main/java/io/errortracker/ErrorTrackerWebClientFilter.java \
        error-tracker-java/src/test/java/io/errortracker/ErrorTrackerWebClientFilterTest.java
git commit -m "Add ErrorTrackerWebClientFilter with integration tests"
```

---

## Chunk 4: Feign ErrorDecoder

### Task 6: Feign ErrorDecoder — unit + integration tests + implementation

**Files:**
- Create: `error-tracker-java/src/main/java/io/errortracker/ErrorTrackerFeignErrorDecoder.java`
- Create: `error-tracker-java/src/test/java/io/errortracker/ErrorTrackerFeignErrorDecoderTest.java`

- [ ] **Step 1: Write failing tests**

Create `src/test/java/io/errortracker/ErrorTrackerFeignErrorDecoderTest.java`:

```java
package io.errortracker;

import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import feign.Feign;
import feign.RequestLine;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.Collection;
import java.util.Map;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ErrorTrackerFeignErrorDecoderTest {

    @Test
    void decodeWrapsResponseInOutboundHttpException() {
        ErrorTrackerFeignErrorDecoder decoder = new ErrorTrackerFeignErrorDecoder();

        feign.Response response = feign.Response.builder()
            .status(503)
            .reason("Service Unavailable")
            .request(feign.Request.create(
                feign.Request.HttpMethod.POST,
                "https://api.payment.io/v1/charges",
                Map.of(),
                null,
                null,
                null
            ))
            .headers(Map.<String, Collection<String>>of())
            .build();

        Exception result = decoder.decode("SomeClient#someMethod()", response);

        assertThat(result).isInstanceOf(OutboundHttpException.class);
        OutboundHttpException ohe = (OutboundHttpException) result;
        assertThat(ohe.getStatusCode()).isEqualTo(503);
        assertThat(ohe.getHttpMethod()).isEqualTo("POST");
        assertThat(ohe.getUrl()).isEqualTo("https://api.payment.io/v1/charges");
    }

    @Nested
    class IntegrationTest {

        @RegisterExtension
        static WireMockExtension wm = WireMockExtension.newInstance()
            .options(wireMockConfig().dynamicPort())
            .build();

        interface TestClient {
            @RequestLine("GET /resource")
            String getResource();
        }

        @Test
        void feignClientThrowsOutboundHttpExceptionOn4xx() {
            wm.stubFor(get("/resource").willReturn(aResponse().withStatus(404)));

            TestClient client = Feign.builder()
                .errorDecoder(new ErrorTrackerFeignErrorDecoder())
                .target(TestClient.class, wm.baseUrl());

            assertThatThrownBy(client::getResource)
                .isInstanceOf(OutboundHttpException.class)
                .satisfies(ex -> {
                    OutboundHttpException ohe = (OutboundHttpException) ex;
                    assertThat(ohe.getStatusCode()).isEqualTo(404);
                    assertThat(ohe.getHttpMethod()).isEqualTo("GET");
                });
        }
    }
}
```

- [ ] **Step 2: Run tests to verify they fail**

```bash
cd error-tracker-java && mvn test -Dtest=ErrorTrackerFeignErrorDecoderTest -q
```

Expected: FAIL — `ErrorTrackerFeignErrorDecoder` does not exist yet

- [ ] **Step 3: Implement the ErrorDecoder**

Create `src/main/java/io/errortracker/ErrorTrackerFeignErrorDecoder.java`:

```java
package io.errortracker;

import feign.Response;
import feign.codec.ErrorDecoder;

public class ErrorTrackerFeignErrorDecoder implements ErrorDecoder {

    private final ErrorDecoder delegate = new Default();

    @Override
    public Exception decode(String methodKey, Response response) {
        String method = response.request().httpMethod().name();
        String url = response.request().url();
        int statusCode = response.status();
        Exception cause = delegate.decode(methodKey, response);
        return new OutboundHttpException(method, url, statusCode, cause);
    }
}
```

- [ ] **Step 4: Run tests to verify they pass**

```bash
cd error-tracker-java && mvn test -Dtest=ErrorTrackerFeignErrorDecoderTest -q
```

Expected: BUILD SUCCESS

- [ ] **Step 5: Commit**

```bash
git add error-tracker-java/src/main/java/io/errortracker/ErrorTrackerFeignErrorDecoder.java \
        error-tracker-java/src/test/java/io/errortracker/ErrorTrackerFeignErrorDecoderTest.java
git commit -m "Add ErrorTrackerFeignErrorDecoder with unit and integration tests"
```

---

## Chunk 5: Auto-configuration

### Task 7: Wire everything into auto-configuration

**Files:**
- Modify: `error-tracker-java/src/main/java/io/errortracker/ErrorTrackerAutoConfiguration.java`
- Modify: `error-tracker-java/src/main/java/io/errortracker/ErrorTrackerProperties.java`

- [ ] **Step 1: Add httpInterceptionEnabled to ErrorTrackerProperties**

In `ErrorTrackerProperties.java`, add field + accessors:

```java
private boolean httpInterceptionEnabled = true;

public boolean isHttpInterceptionEnabled() { return httpInterceptionEnabled; }
public void setHttpInterceptionEnabled(boolean httpInterceptionEnabled) {
    this.httpInterceptionEnabled = httpInterceptionEnabled;
}
```

Property key: `error-tracker.http-interception-enabled` (Spring Boot maps camelCase to kebab-case automatically).

- [ ] **Step 2: Replace ErrorTrackerAutoConfiguration.java**

```java
package io.errortracker;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.client.RestTemplateCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@AutoConfiguration
@EnableConfigurationProperties(ErrorTrackerProperties.class)
public class ErrorTrackerAutoConfiguration {

    @Bean
    public ErrorSender errorSender(ErrorTrackerProperties props) {
        return new ErrorSender(props.getEndpoint(), props.getApiKey());
    }

    @Bean
    public ErrorTrackerExceptionHandler errorTrackerExceptionHandler(ErrorSender sender) {
        return new ErrorTrackerExceptionHandler(sender);
    }

    @Configuration
    @ConditionalOnProperty(name = "error-tracker.http-interception-enabled", matchIfMissing = true)
    static class HttpInterceptionConfiguration {

        @Configuration
        @ConditionalOnClass(name = "org.springframework.web.client.RestTemplate")
        static class RestTemplateConfig {
            @Bean
            public RestTemplateCustomizer errorTrackerRestTemplateCustomizer() {
                return restTemplate -> restTemplate.getInterceptors()
                    .add(new ErrorTrackerRestTemplateInterceptor());
            }
        }

        @Configuration
        @ConditionalOnClass(name = "org.springframework.web.reactive.function.client.WebClient")
        static class WebClientConfig {
            @Bean
            public ErrorTrackerWebClientFilter errorTrackerWebClientFilter() {
                return new ErrorTrackerWebClientFilter();
            }

            @Bean
            public org.springframework.boot.web.reactive.function.client.WebClientCustomizer errorTrackerWebClientCustomizer(
                    ErrorTrackerWebClientFilter filter) {
                return builder -> builder.filter(filter);
            }
        }

        @Configuration
        @ConditionalOnClass(name = "feign.codec.ErrorDecoder")
        static class FeignConfig {
            @Bean
            @ConditionalOnMissingBean(feign.codec.ErrorDecoder.class)
            public ErrorTrackerFeignErrorDecoder errorTrackerFeignErrorDecoder() {
                return new ErrorTrackerFeignErrorDecoder();
            }
        }
    }
}
```

- [ ] **Step 3: Run full test suite**

```bash
cd error-tracker-java && mvn test -q
```

Expected: BUILD SUCCESS — all tests pass

- [ ] **Step 4: Commit**

```bash
git add error-tracker-java/src/main/java/io/errortracker/ErrorTrackerAutoConfiguration.java \
        error-tracker-java/src/main/java/io/errortracker/ErrorTrackerProperties.java
git commit -m "Wire HTTP interceptors into auto-configuration"
```

---

### Task 8: Final verification

- [ ] **Step 1: Run full test suite**

```bash
cd error-tracker-java && mvn test
```

Expected: BUILD SUCCESS — all tests pass, no warnings

- [ ] **Step 2: Confirm all new files exist**

```bash
ls error-tracker-java/src/main/java/io/errortracker/
```

Expected output includes:
- `OutboundHttpException.java`
- `ErrorTrackerRestTemplateInterceptor.java`
- `ErrorTrackerWebClientFilter.java`
- `ErrorTrackerFeignErrorDecoder.java`

- [ ] **Step 3: Final commit**

```bash
git add -A
git commit -m "HTTP client interceptors complete"
```

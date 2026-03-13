# Design: Outbound & Inbound HTTP Body Capture

**Date:** 2026-03-13

## Overview

Capture the request body of outbound HTTP calls (RestTemplate, WebClient, Feign) and inbound HTTP requests when an error occurs. Bodies are masked client-side before transmission, stored as a sliding window of the last 5 occurrences per error, and analyzed by AI to detect patterns.

## Decisions

| Decision | Choice |
|---|---|
| JSON library | `jackson-databind` — already a compile dependency in `error-tracker-java` |
| `spring-webmvc` | Already optional compile dependency — no pom.xml changes |
| Sliding window concurrency | MongoDB atomic `$push/$slice` on update path; plain `repo.save()` on first ingestion |
| Dashboard layout | Single "Request" card — inbound and outbound inside (status quo) |
| Analysis input | Whichever body list is larger (outbound on tie) — not combined |
| `LlmService` backward compat | `analyzeBodyPattern` added as `default` method on the interface (empty default) — existing real implementations compile without changes |
| `bodyMaxBytes` unit | Characters (not bytes) — field renamed `bodyMaxChars` in code |
| WebClient body capture | Opt-in via request attribute `error-tracker.request-body` set by the caller — documented limitation |
| `TaskExecutor` qualifier | `@Qualifier("errorTrackerTaskExecutor")` on the constructor parameter to avoid ambiguity with Spring Boot's default executor |

---

## 1. `ErrorTrackerProperties`

New fields (with standard getters/setters):

```java
private boolean captureOutboundHttpBody = false;
private boolean captureInboundHttpBody  = false;
private List<String> maskFields         = Collections.emptyList();
private int bodyMaxChars                = 2048;
```

Properties:

```properties
error-tracker.capture-outbound-http-body=false
error-tracker.capture-inbound-http-body=false
error-tracker.mask-fields=password,token,secret
error-tracker.body-max-chars=2048
```

---

## 2. `BodyMasker` (new class, package `io.errortracker`)

Constructor: `BodyMasker(ErrorTrackerProperties properties)`

Method: `String mask(byte[] body, String contentType)`

All call sites pass `byte[]`. String callers convert: `s.getBytes(StandardCharsets.UTF_8)`.

**Algorithm:**
1. null/empty body → return `null`
2. contentType null or not containing `application/json` → return `[non-JSON body omitted]`
3. Parse bytes with Jackson `ObjectMapper`; parse exception → return `[unparseable body]`
4. Walk top-level `ObjectNode` fields; replace values of names in `maskFields` with `TextNode("***")`
5. Serialize back to JSON string
6. If string length > `bodyMaxChars`, truncate at `bodyMaxChars` chars and append ` [truncated]`

---

## 3. `OutboundHttpException`

Add `private final String outboundBody;`. Keep the 4-arg constructor as a delegate (so `ErrorTrackerResponseErrorHandler` compiles unchanged):

```java
private final String outboundBody;

public OutboundHttpException(String httpMethod, String url, Integer statusCode, Throwable cause) {
    this(httpMethod, url, statusCode, cause, null);
}

public OutboundHttpException(String httpMethod, String url, Integer statusCode, Throwable cause, String outboundBody) {
    super("HTTP call failed - " + httpMethod + " " + url, cause);
    this.url = url; this.httpMethod = httpMethod;
    this.statusCode = statusCode; this.outboundBody = outboundBody;
}

public String getOutboundBody() { return outboundBody; }
```

---

## 4. `RequestContext`

Add two nullable fields with getters/setters:

```java
private String outboundBody;
private String inboundBody;
```

Jackson serializes getter names → JSON keys `"outboundBody"` and `"inboundBody"`.

---

## 5. `ErrorTrackerExceptionHandler`

**Replace** existing 1-arg constructor with 3-arg. Existing tests must be updated to instantiate with 3 args (mocking `BodyMasker` and `ErrorTrackerProperties`):

```java
public ErrorTrackerExceptionHandler(ErrorSender sender, BodyMasker bodyMasker, ErrorTrackerProperties properties)
```

In `handle()`, after the existing outbound block:

```java
if (ex instanceof OutboundHttpException outbound) {
    ctx.setOutboundUrl(outbound.getUrl());
    ctx.setOutboundMethod(outbound.getHttpMethod());
    ctx.setOutboundStatusCode(outbound.getStatusCode());
    ctx.setOutboundBody(outbound.getOutboundBody()); // new
}
if (properties.isCaptureInboundHttpBody()
        && request instanceof ContentCachingRequestWrapper wrapper) {
    ctx.setInboundBody(bodyMasker.mask(wrapper.getContentAsByteArray(), request.getContentType()));
}
```

`ContentCachingRequestWrapper` is in `spring-webmvc` (already optional compile). `@RestControllerAdvice` only applies to the servlet stack — WebFlux-only apps never trigger this handler, so the `instanceof` is safe.

**Note:** `ContentCachingRequestWrapper` caches the body bytes after the first read, so Spring MVC `@RequestBody` controllers continue to work normally — no double-read issue.

---

## 6. `ErrorTrackerAutoConfiguration`

`BodyMasker` is declared as a `@Bean` at the **root** `ErrorTrackerAutoConfiguration` level so all nested config classes can inject it as a `@Bean` method parameter:

```java
// root level
@Bean
public BodyMasker bodyMasker(ErrorTrackerProperties props) {
    return new BodyMasker(props);
}

// REPLACE existing errorTrackerExceptionHandler bean
@Bean
public ErrorTrackerExceptionHandler errorTrackerExceptionHandler(
        ErrorSender sender, BodyMasker bodyMasker, ErrorTrackerProperties props) {
    return new ErrorTrackerExceptionHandler(sender, bodyMasker, props);
}

// root level — unrelated to HttpInterceptionConfiguration
@Bean
@ConditionalOnProperty(name = "error-tracker.capture-inbound-http-body", havingValue = "true")
public FilterRegistrationBean<ErrorTrackerContentCachingFilter> errorTrackerContentCachingFilter() {
    var bean = new FilterRegistrationBean<>(new ErrorTrackerContentCachingFilter());
    bean.setOrder(Ordered.HIGHEST_PRECEDENCE);
    return bean;
}
```

Inside each nested config class, inject `BodyMasker` as a `@Bean` method parameter:

```java
// RestTemplateConfig
@Bean
public RestTemplateCustomizer errorTrackerRestTemplateCustomizer(
        ErrorTrackerProperties props, BodyMasker bodyMasker) {
    return restTemplate -> {
        restTemplate.getInterceptors().add(new ErrorTrackerRestTemplateInterceptor(props, bodyMasker));
        restTemplate.setErrorHandler(new ErrorTrackerResponseErrorHandler());
    };
}

// WebClientConfig
@Bean
public ErrorTrackerWebClientFilter errorTrackerWebClientFilter(
        ErrorTrackerProperties props, BodyMasker bodyMasker) {
    return new ErrorTrackerWebClientFilter(props, bodyMasker);
}

// FeignConfig
@Bean
@ConditionalOnMissingBean(feign.codec.ErrorDecoder.class)
public ErrorTrackerFeignErrorDecoder errorTrackerFeignErrorDecoder(
        ErrorTrackerProperties props, BodyMasker bodyMasker) {
    return new ErrorTrackerFeignErrorDecoder(props, bodyMasker);
}
```

---

## 7. Interceptor changes

### `ErrorTrackerRestTemplateInterceptor`

Constructor: `(ErrorTrackerProperties properties, BodyMasker bodyMasker)`

Body is captured from `byte[] body` **before** `execution.execute()`. The catch block for `OutboundHttpException` (thrown by `ErrorTrackerResponseErrorHandler`) is changed to re-wrap with the captured body (re-wrapping is necessary because fields are final):

```java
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
        // re-wrap to attach captured body; preserves cause chain
        throw new OutboundHttpException(ex.getHttpMethod(), ex.getUrl(), ex.getStatusCode(), ex.getCause(), finalBody);
    } catch (HttpStatusCodeException ex) {
        // defensive fallback (error handler not installed)
        throw new OutboundHttpException(method, url, ex.getStatusCode().value(), ex, finalBody);
    } catch (IOException ex) {
        throw new OutboundHttpException(method, url, null, ex, finalBody);
    }
}
```

`ErrorTrackerResponseErrorHandler` is not changed.

### `ErrorTrackerWebClientFilter`

Constructor: `(ErrorTrackerProperties properties, BodyMasker bodyMasker)`

Body is read from the `error-tracker.request-body` request attribute **before** the reactive chain (so it is captured as a `final` variable visible to both lambdas):

```java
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
                int status = response.statusCode().value();
                return response.releaseBody()
                    .then(Mono.error(new OutboundHttpException(method, url, status, null, finalBody)));
            }
            return Mono.just(response);
        })
        .onErrorMap(
            e -> !(e instanceof OutboundHttpException) && !Exceptions.isCancel(e),
            e -> new OutboundHttpException(method, url, null, e, finalBody)
        );
}
```

**Known limitation:** if the application does not set the `error-tracker.request-body` attribute, body capture is silently skipped. Example usage:

```java
webClient.post()
    .uri("/endpoint")
    .attribute("error-tracker.request-body", jsonBody)
    .bodyValue(jsonBody)
    .retrieve()
    ...
```

Document this in the README.

### `ErrorTrackerFeignErrorDecoder`

Constructor: `(ErrorTrackerProperties properties, BodyMasker bodyMasker)`

```java
public Exception decode(String methodKey, Response response) {
    String method = response.request().httpMethod().name();
    String url = response.request().url();
    int statusCode = response.status();
    Exception cause = delegate.decode(methodKey, response);

    String capturedBody = null;
    if (properties.isCaptureOutboundHttpBody()) {
        byte[] body = response.request().body(); // null for bodyless requests — BodyMasker handles null
        String contentType = firstHeader(response.request().headers(), "Content-Type");
        capturedBody = bodyMasker.mask(body, contentType);
    }
    return new OutboundHttpException(method, url, statusCode, cause, capturedBody);
}

private String firstHeader(Map<String, Collection<String>> headers, String name) {
    Collection<String> vals = headers.get(name);
    return (vals != null && !vals.isEmpty()) ? vals.iterator().next() : null;
}
```

### `ErrorTrackerContentCachingFilter` (new, package `io.errortracker`)

```java
public class ErrorTrackerContentCachingFilter implements Filter {
    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        chain.doFilter(new ContentCachingRequestWrapper((HttpServletRequest) request), response);
    }
}
```

---

## 8. Data Flow: lib → backend

`RequestContext.outboundBody` / `.inboundBody` are serialized by Jackson into the `request` JSON object and sent by `ErrorSender`. `ErrorIngestionService` extracts them:

```java
Map<String, Object> requestMap = (Map<String, Object>) payload.get("request");
String outboundBody = requestMap != null ? (String) requestMap.get("outboundBody") : null;
String inboundBody  = requestMap != null ? (String) requestMap.get("inboundBody")  : null;
```

---

## 9. `ErrorDocument`

```java
private List<String> outboundRequestBodies = new ArrayList<>();
private List<String> inboundRequestBodies  = new ArrayList<>();
private String bodyPatternAnalysis;

public List<String> getOutboundRequestBodies() {
    return outboundRequestBodies != null ? outboundRequestBodies : Collections.emptyList();
}
public List<String> getInboundRequestBodies() {
    return inboundRequestBodies != null ? inboundRequestBodies : Collections.emptyList();
}
public String getBodyPatternAnalysis() { return bodyPatternAnalysis; }
public void setBodyPatternAnalysis(String v) { this.bodyPatternAnalysis = v; }
```

Getters return unmodifiable empty list for legacy documents loaded from MongoDB — do **not** call `.add()` on the getter result. Only use direct field access on freshly created documents.

---

## 10. `ErrorIngestionService`

### New dependencies

**Replace** 2-arg constructor with 4-arg. Add `@Qualifier` on `TaskExecutor` to avoid ambiguity with Spring Boot's default executor:

```java
public ErrorIngestionService(
        ErrorDocumentRepository repo,
        LlmService llmService,
        MongoTemplate mongoTemplate,
        @Qualifier("errorTrackerTaskExecutor") TaskExecutor taskExecutor) { ... }
```

### `TaskExecutor` bean

Defined in new class `ErrorTrackerBackendConfig` in package `io.errortracker.backend.config`:

```java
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

### Body extraction

At the start of `ingest()`, extract body strings from the request map:

```java
Map<String, Object> requestMap = (Map<String, Object>) payload.get("request");
String outboundBody = requestMap != null ? (String) requestMap.get("outboundBody") : null;
String inboundBody  = requestMap != null ? (String) requestMap.get("inboundBody")  : null;
```

### First ingestion path

Append to list fields before `repo.save()`:

```java
if (outboundBody != null) doc.getOutboundRequestBodies().add(outboundBody);
if (inboundBody  != null) doc.getInboundRequestBodies().add(inboundBody);
ErrorDocument saved = repo.save(doc);
```

(On a new document the fields are initialized as `new ArrayList<>()` — `.add()` is safe.)

### Update path

After `repo.save(doc)` (which persists count/timestamps/request map but does not touch the body list fields), apply atomic push:

```java
private static final int BODY_WINDOW_SIZE = 5;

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
```

### Body pattern analysis trigger

Only runs when at least one body was appended. Re-fetches document to get current list sizes. Under eventual consistency the re-fetch may return stale data — the trigger may be delayed by one occurrence (accepted trade-off):

```java
if (outboundBody != null || inboundBody != null) {
    String docId = doc.getId();
    ErrorDocument refreshed = repo.findById(docId).orElse(doc);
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
```

The existing synchronous `llmService.analyze()` call is left unchanged (out of scope).

---

## 11. `LlmService`

Add `analyzeBodyPattern` as a `default` method so existing real implementations compile without changes:

```java
default String analyzeBodyPattern(List<String> bodies) {
    return null;
}
```

`StubLlmService` overrides it:

```java
@Override
public String analyzeBodyPattern(List<String> bodies) {
    return "Body pattern analysis unavailable — stub LLM active.";
}
```

`bodies` is ordered oldest-first.

---

## 12. Error Detail page (`error-detail.html`)

The controller passes a full `ErrorDocument` to the model — new fields accessible via standard Thymeleaf property access.

**After inbound meta-grid** (before the outbound nested div):

```html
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

**Inside the existing outbound `th:if` div, after outbound meta-grid:**

```html
<div th:if="${not #lists.isEmpty(error.outboundRequestBodies)}" style="margin-top:12px;">
    <p class="section-title">Outbound Request Bodies</p>
    <div th:each="body, stat : ${error.outboundRequestBodies}" style="margin-bottom:8px;">
        <div style="font-size:11px;color:#999;margin-bottom:2px;"
             th:text="'Body ' + ${stat.index + 1} + ' of ' + ${stat.size}"></div>
        <pre style="background:#fafafa;border-left:3px solid #1a56db;padding:8px 12px;border-radius:0 4px 4px 0;font-size:12px;margin:0;"
             th:text="${body}"></pre>
    </div>
</div>
```

**After outbound bodies div** (still inside outbound `th:if`):

```html
<div th:if="${error.bodyPatternAnalysis != null}" style="margin-top:12px;">
    <p class="section-title">Body Pattern Analysis</p>
    <div class="analysis-box" style="border-left-color:#1a7f3c;"
         th:text="${error.bodyPatternAnalysis}"></div>
</div>
```

---

## 13. Testing

### `error-tracker-java`

- **`BodyMaskerTest`** (new): configured fields masked to `"***"`; non-JSON content type; null content type; invalid JSON; truncation with ` [truncated]`; null body → null; empty body → null
- **`ErrorTrackerContentCachingFilterTest`** (new):
  - `ApplicationContextRunner` test: filter bean present with `capture-inbound-http-body=true`; absent when false/absent
  - Integration test: wrap `MockHttpServletRequest` in real `ContentCachingRequestWrapper`; invoke handler; assert `RequestContext.getInboundBody()` set correctly
- **`ErrorTrackerExceptionHandlerTest`** (update existing): update the 3 existing test instantiations to use the 3-arg constructor with mocked `BodyMasker` and `ErrorTrackerProperties`; add new cases for outbound body transfer and inbound body capture
- **`ErrorTrackerRestTemplateInterceptorTest`** (extend existing): body captured when enabled; `OutboundHttpException` re-wrapped with body; null body when disabled
- **`ErrorTrackerWebClientFilterTest`** (extend existing): attribute present → body on exception; absent → null body; disabled → null body
- **`ErrorTrackerFeignErrorDecoderTest`** (extend existing): body from `response.request().body()`; null body (GET) no NPE; disabled → null body

### `error-tracker-backend`

- **`ErrorIngestionServiceTest`** (extend existing): new doc → body in list before save; update → `mongoTemplate.updateFirst()` with `$push/$slice` called for non-null body; null body → no push; analysis triggered when either list >= 2; outbound on tie; result persisted atomically; inject `SyncTaskExecutor` so async lambda is synchronous in tests
- **`StubLlmServiceTest`** (extend existing): `analyzeBodyPattern(List.of("{}", "{}"))` returns non-null non-empty string

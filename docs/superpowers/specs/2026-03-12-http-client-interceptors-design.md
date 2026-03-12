# HTTP Client Interceptors — Design Spec

**Date:** 2026-03-12
**Status:** Approved

## Goal

Automatically enrich exceptions thrown by outbound HTTP calls with the target URL and HTTP method, so that errors from external APIs appear with full context in the Error Tracker dashboard — without requiring any code changes in the user's app.

## Scope

Support the three most common Spring HTTP clients:
- `RestTemplate`
- `WebClient` (Spring WebFlux)
- Feign (OpenFeign / Spring Cloud OpenFeign)

## Approach

Each interceptor catches outbound HTTP failures and rethrows an `OutboundHttpException` with the URL and method enriched in the message. The original exception is preserved as the `cause`.

`ErrorPayload.from()` is updated to unwrap `OutboundHttpException`, showing the real exception class and location on the dashboard while keeping the enriched URL message visible.

## `OutboundHttpException`

New unchecked exception in the SDK:

```java
public class OutboundHttpException extends RuntimeException {
    private final String url;
    private final String httpMethod;
    private final Integer statusCode; // null if network error (no HTTP response)

    public OutboundHttpException(String httpMethod, String url, Integer statusCode, Throwable cause) {
        super("HTTP call failed — " + httpMethod + " " + url, cause);
        this.url = url;
        this.httpMethod = httpMethod;
        this.statusCode = statusCode;
    }

    public String getUrl() { return url; }
    public String getHttpMethod() { return httpMethod; }
    public Integer getStatusCode() { return statusCode; }
}
```

`statusCode` is `Integer` (nullable). When extracting from Spring 6+ / Boot 3+, use `HttpStatusCode.value()` to get the int value.

## Components

### `ErrorTrackerRestTemplateInterceptor`
- Implements `ClientHttpRequestInterceptor`
- Registered via `RestTemplateCustomizer` bean (applies to `RestTemplate` created via `RestTemplateBuilder`)
- On `IOException`: wraps in `OutboundHttpException(method, url, null, cause)`
- On `HttpStatusCodeException` (covers `HttpClientErrorException`, `HttpServerErrorException`, `RestClientResponseException`): wraps with `statusCode` from `ex.getStatusCode().value()`
- **Limitation**: does not apply to `RestTemplate` created with `new RestTemplate()` directly

### `ErrorTrackerWebClientFilter`
- Implements `ExchangeFilterFunction` — registered as a singleton bean
- Applied via `WebClientCustomizer` bean
- URL and method captured as **local effectively-final variables** inside the filter lambda (never as instance fields — filter is a singleton, instance fields would cause race conditions under concurrent requests)
- Uses `onErrorMap(e -> !Exceptions.isCancel(e), e -> new OutboundHttpException(...))` — uses Reactor's `Exceptions.isCancel()` to correctly exclude all Reactor cancellation signals, not just JDK `CancellationException`
- Populates `statusCode` from `WebClientResponseException.getStatusCode().value()` when available; `null` for network errors

### `ErrorTrackerFeignErrorDecoder`
- Implements `feign.codec.ErrorDecoder` — the idiomatic Feign extension point for non-2xx HTTP responses
- Receives the full `feign.Response` (URL, method, status code) and wraps in `OutboundHttpException`
- Registered as `@Bean` with `@ConditionalOnClass(feign.codec.ErrorDecoder.class)` and `@ConditionalOnMissingBean(ErrorDecoder.class)` — if the user already has a custom `ErrorDecoder`, this bean is skipped to avoid conflict
- **Limitation**: only handles non-2xx HTTP responses; network-level failures (connection refused, timeout) are not captured by `ErrorDecoder` and surface as raw exceptions without enrichment

### `ErrorPayload.from()` update
When the top-level exception is `OutboundHttpException`:
- `exceptionClass` → cause's class name
- `topClass/topMethod/topLine` → cause's stack trace top element; if cause stack trace is empty or null, falls back to the wrapper's stack trace top element
- `message` → enriched message from the wrapper (includes URL + method)

## Auto-configuration structure

Two-level nesting to combine `@ConditionalOnProperty` and `@ConditionalOnClass` cleanly:

```
ErrorTrackerAutoConfiguration
└── HttpInterceptionConfiguration  ← @ConditionalOnProperty("error-tracker.http-interception.enabled", true)
    ├── RestTemplateInterceptorConfig  ← @ConditionalOnClass(RestTemplate.class)
    ├── WebClientFilterConfig          ← @ConditionalOnClass(WebClient.class)
    └── FeignErrorDecoderConfig        ← @ConditionalOnClass(feign.codec.ErrorDecoder.class)
```

Global opt-out:

```properties
error-tracker.http-interception.enabled=false
```

Default is `true`.

## Known limitations

- `RestTemplate` created with `new RestTemplate()` is not intercepted
- Feign network-level failures (not HTTP responses) are not enriched
- WebFlux `Mono`/`Flux` cancellations are not captured
- Users with a custom `ErrorDecoder` bean: Feign interception is automatically skipped (`@ConditionalOnMissingBean`)
- Users with `@ControllerAdvice` catching `HttpStatusCodeException`, `HttpClientErrorException`, `HttpServerErrorException`, or `RestClientResponseException` will no longer match after wrapping — they must also catch `OutboundHttpException` or its cause
- No per-client opt-out (global only)
- Non-Spring HTTP clients out of scope

## Out of scope

- Capturing successful responses
- Metrics or latency tracking
- Retry logic
- Non-Spring HTTP clients used directly

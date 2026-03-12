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

Each interceptor wraps the outbound call, catches exceptions, and rethrows a new exception with an enriched message:

```
HTTP call failed — POST https://api.payment-gateway.io/v1/charges
Caused by: [original exception]
```

The enriched exception bubbles up normally to the existing `ErrorTrackerExceptionHandler`, which captures and sends it to the backend. No duplication of sending logic.

## Components

### `ErrorTrackerRestTemplateInterceptor`
- Implements `ClientHttpRequestInterceptor`
- Registered via `RestTemplateCustomizer` bean
- Activated with `@ConditionalOnClass(RestTemplate.class)`

### `ErrorTrackerWebClientFilter`
- Implements `ExchangeFilterFunction`
- Registered as a bean, applied via `WebClientCustomizer`
- Activated with `@ConditionalOnClass(WebClient.class)`
- Handles reactive error propagation via `onErrorMap`

### `ErrorTrackerFeignInterceptor`
- Implements `feign.RequestInterceptor`
- Stores outbound URL/method in a `ThreadLocal` per request
- A companion `feign.codec.ErrorDecoder` wraps the exception on error response
- Activated with `@ConditionalOnClass(feign.RequestInterceptor.class)`

## Auto-configuration

All three beans registered in `ErrorTrackerAutoConfiguration` with `@ConditionalOnClass` guards — only activated if the corresponding dependency is on the classpath. Zero configuration required from the user.

## Error format

All three interceptors produce the same message format:

```
HTTP call failed — {METHOD} {URL}
```

With the original exception set as the cause, preserving the full original stacktrace.

## Out of scope

- Capturing successful responses
- Metrics or latency tracking
- Retry logic
- Non-Spring HTTP clients (OkHttp, Apache HttpClient used directly)

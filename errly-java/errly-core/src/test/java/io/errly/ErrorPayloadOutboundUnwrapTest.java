package io.errly;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ErrorPayloadOutboundUnwrapTest {

    @Test
    void unwrapsCauseExceptionClassNotWrapper() {
        RuntimeException cause = new IllegalStateException("db timeout");
        OutboundHttpException wrapper = new OutboundHttpException("GET", "https://api.example.com", null, cause);

        ErrorPayload payload = ErrorPayload.from(wrapper);

        assertThat(payload.getExceptionClass())
            .isEqualTo("java.lang.IllegalStateException")
            .doesNotContain("OutboundHttpException");
    }

    @Test
    void messageContainsUrlFromWrapper() {
        RuntimeException cause = new RuntimeException("timeout");
        OutboundHttpException wrapper = new OutboundHttpException("POST", "https://api.payment.io/charge", 503, cause);

        ErrorPayload payload = ErrorPayload.from(wrapper);

        assertThat(payload.getMessage())
            .contains("https://api.payment.io/charge")
            .doesNotContain("timeout");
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

        assertThat(payload.getTopClass()).isNotNull();
    }

    @Test
    void regularExceptionNotAffected() {
        RuntimeException ex = new RuntimeException("normal error");

        ErrorPayload payload = ErrorPayload.from(ex);

        assertThat(payload.getExceptionClass()).isEqualTo("java.lang.RuntimeException");
        assertThat(payload.getMessage()).isEqualTo("normal error");
    }

    @Test
    void outboundWrapperPrefersConfiguredSourceCodeFrameWhenCauseStartsInLibrary() {
        RuntimeException cause = new RuntimeException("bad payload");
        cause.setStackTrace(new StackTraceElement[] {
            frame("com.fasterxml.jackson.core.JsonParser", "_constructError", "JsonParser.java", 2477),
            frame("com.myapp.partner.PartnerClient", "fetchOrder", "PartnerClient.java", 30)
        });

        OutboundHttpException wrapper = new OutboundHttpException("GET", "https://api.example.com", 502, cause);
        wrapper.setStackTrace(new StackTraceElement[] {
            frame("io.errly.ErrlyRestTemplateInterceptor", "intercept", "ErrlyRestTemplateInterceptor.java", 49),
            frame("org.springframework.web.client.RestTemplate", "doExecute", "RestTemplate.java", 765),
            frame("com.myapp.partner.PartnerClient", "fetchOrder", "PartnerClient.java", 30)
        });

        ErrorPayload payload = ErrorPayload.from(wrapper, List.of("com.myapp"));

        assertThat(payload.getTopClass()).isEqualTo("com.myapp.partner.PartnerClient");
        assertThat(payload.getTopMethod()).isEqualTo("fetchOrder");
        assertThat(payload.getTopLine()).isEqualTo(30);
    }

    private static StackTraceElement frame(String className, String methodName, String fileName, int lineNumber) {
        return new StackTraceElement(className, methodName, fileName, lineNumber);
    }
}

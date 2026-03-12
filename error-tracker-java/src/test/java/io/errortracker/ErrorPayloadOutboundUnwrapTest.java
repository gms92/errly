package io.errortracker;

import org.junit.jupiter.api.Test;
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
}

package io.errly;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ErrorPayloadTest {

    @Test
    void buildsPayloadFromException() {
        RuntimeException ex = new RuntimeException("something went wrong");
        ErrorPayload payload = ErrorPayload.from(ex);

        assertThat(payload.getExceptionClass()).isEqualTo("java.lang.RuntimeException");
        assertThat(payload.getMessage()).isEqualTo("something went wrong");
        assertThat(payload.getStacktrace()).isNotEmpty();
        assertThat(payload.getTimestamp()).isNotNull();
    }

    @Test
    void extractsTopFrameInfo() {
        RuntimeException ex = new RuntimeException("test");
        ErrorPayload payload = ErrorPayload.from(ex);

        assertThat(payload.getTopClass()).isNotEmpty();
        assertThat(payload.getTopMethod()).isNotEmpty();
        assertThat(payload.getTopLine()).isGreaterThan(0);
    }

    @Test
    void capturesJvmContext() {
        ErrorPayload payload = ErrorPayload.from(new RuntimeException("test"));

        assertThat(payload.getJvm()).isNotNull();
        assertThat(payload.getJvm().getMemoryUsedBytes()).isGreaterThan(0);
        assertThat(payload.getJvm().getActiveThreads()).isGreaterThan(0);
    }

    @Test
    void prefersConfiguredSourceCodeFrameOverThirdPartyFrame() {
        RuntimeException ex = new RuntimeException("invalid json");
        ex.setStackTrace(new StackTraceElement[] {
            frame("com.fasterxml.jackson.core.JsonParser", "_constructError", "JsonParser.java", 2477),
            frame("com.myapp.partner.PartnerClient", "fetchOrder", "PartnerClient.java", 30),
            frame("com.myapp.orders.OrderService", "syncOrder", "OrderService.java", 58)
        });

        ErrorPayload payload = ErrorPayload.from(ex, List.of("com.myapp"));

        assertThat(payload.getTopClass()).isEqualTo("com.myapp.partner.PartnerClient");
        assertThat(payload.getTopMethod()).isEqualTo("fetchOrder");
        assertThat(payload.getTopLine()).isEqualTo(30);
    }

    private static StackTraceElement frame(String className, String methodName, String fileName, int lineNumber) {
        return new StackTraceElement(className, methodName, fileName, lineNumber);
    }
}

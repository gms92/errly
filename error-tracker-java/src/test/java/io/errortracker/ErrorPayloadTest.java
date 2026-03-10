package io.errortracker;

import org.junit.jupiter.api.Test;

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
}

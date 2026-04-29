package io.errly;

import org.junit.jupiter.api.Test;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class TrackedMethodPayloadTest {

    @Test
    void exposesTrackedMethodContract() {
        TrackedMethodPayload payload = new TrackedMethodPayload(
                "billing",
                "io.errly.SampleService",
                "charge",
                42L,
                "success",
                Instant.parse("2026-04-11T12:34:56Z"));

        assertThat(payload.group()).isEqualTo("billing");
        assertThat(payload.className()).isEqualTo("io.errly.SampleService");
        assertThat(payload.methodName()).isEqualTo("charge");
        assertThat(payload.durationMs()).isEqualTo(42L);
        assertThat(payload.status()).isEqualTo("success");
        assertThat(payload.timestamp()).isEqualTo(Instant.parse("2026-04-11T12:34:56Z"));
    }
}

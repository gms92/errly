package io.errly;

import java.time.Instant;

public record TrackedMethodPayload(
        String group,
        String className,
        String methodName,
        long durationMs,
        String status,
        Instant timestamp
) {
}

package io.errly.backend.boundaries;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;

public record IngestTrackedMethodRequest(
        String group,
        @NotBlank String className,
        @NotBlank String methodName,
        @NotNull @Min(0) Long durationMs,
        @NotBlank String status,
        @NotNull Instant timestamp
) {}

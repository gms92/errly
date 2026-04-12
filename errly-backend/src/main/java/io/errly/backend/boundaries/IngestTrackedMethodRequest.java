package io.errly.backend.boundaries;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.time.Instant;

public record IngestTrackedMethodRequest(
        String group,
        @NotBlank String className,
        @NotBlank String methodName,
        @NotNull @Min(0) Long durationMs,
        @NotBlank @Pattern(regexp = "success|error") String status,
        @NotNull Instant timestamp
) {}

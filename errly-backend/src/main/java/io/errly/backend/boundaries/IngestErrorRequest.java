package io.errly.backend.boundaries;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.Map;

public record IngestErrorRequest(
        @NotBlank String exceptionClass,
        @NotBlank String message,
        @NotBlank String stacktrace,
        @NotBlank String topClass,
        @NotBlank String topMethod,
        @NotNull Integer topLine,
        Map<String, Object> request,
        Map<String, Object> jvm
) {}

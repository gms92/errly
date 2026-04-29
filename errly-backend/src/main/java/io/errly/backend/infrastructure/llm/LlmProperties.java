package io.errly.backend.infrastructure.llm;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "errly.llm")
public record LlmProperties(
        boolean enabled,
        String provider,
        String model,
        String baseUrl,
        String apiKey,
        int timeoutMillis,
        int maxInputChars
) {
}

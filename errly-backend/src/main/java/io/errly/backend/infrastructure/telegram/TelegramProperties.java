package io.errly.backend.infrastructure.telegram;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "errly.telegram")
public record TelegramProperties(
        boolean enabled,
        String botToken,
        String botUsername,
        String baseUrl
) {}

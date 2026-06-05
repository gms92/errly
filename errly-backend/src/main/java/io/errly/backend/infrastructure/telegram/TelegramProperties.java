package io.errly.backend.infrastructure.telegram;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "errly.telegram")
public record TelegramProperties(
        boolean enabled,
        String botToken,
        String botUsername,
        String baseUrl
) {}

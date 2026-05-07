package io.errly.backend.infrastructure.discord;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "errly.discord")
public record DiscordProperties(
        boolean enabled,
        String clientId,
        String clientSecret,
        String redirectUri,
        String scopes,
        String permissions,
        String botToken,
        String baseUrl
) {}

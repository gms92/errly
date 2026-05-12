package io.errly.backend.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "errly.local-dev-auth")
public record LocalDevAuthProperties(
        boolean enabled,
        String email,
        String password
) {
}

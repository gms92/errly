package io.errly.backend.infrastructure.slack;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "errly.slack")
public record SlackProperties(
        boolean enabled,
        String clientId,
        String clientSecret,
        String redirectUri,
        String scopes,
        String baseUrl,
        boolean localDevWorkspaceEnabled,
        String localDevWorkspaceTeamId,
        String localDevWorkspaceTeamName
) {}

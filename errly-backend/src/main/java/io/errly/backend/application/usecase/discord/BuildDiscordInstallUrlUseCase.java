package io.errly.backend.application.usecase.discord;

import io.errly.backend.infrastructure.discord.DiscordProperties;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

@Component
public class BuildDiscordInstallUrlUseCase {

    private final DiscordProperties properties;

    public BuildDiscordInstallUrlUseCase(DiscordProperties properties) {
        this.properties = properties;
    }

    public record Input(String userEmail) {}
    public record Output(String url) {}

    public Output execute(Input input) {
        String url = UriComponentsBuilder
                .fromUriString("https://discord.com/oauth2/authorize")
                .queryParam("response_type", "code")
                .queryParam("client_id", properties.clientId())
                .queryParam("scope", properties.scopes())
                .queryParam("permissions", properties.permissions())
                .queryParam("redirect_uri", properties.redirectUri())
                .build()
                .toUriString();
        return new Output(url);
    }
}

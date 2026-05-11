package io.errly.backend.application.usecase.discord;

import io.errly.backend.infrastructure.discord.DiscordProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

@Component
public class BuildDiscordInstallUrlUseCase {

    private static final Logger log = LoggerFactory.getLogger(BuildDiscordInstallUrlUseCase.class);

    private final DiscordProperties properties;

    public BuildDiscordInstallUrlUseCase(DiscordProperties properties) {
        this.properties = properties;
    }

    public record Input(String userEmail) {}
    public record Output(String url) {}

    public Output execute(Input input) {
        log.info("Building Discord install url userEmail={} redirectUri={} scopes={} permissions={}",
                input.userEmail(), properties.redirectUri(), properties.scopes(), properties.permissions());
        String url = UriComponentsBuilder
                .fromUriString("https://discord.com/oauth2/authorize")
                .queryParam("response_type", "code")
                .queryParam("client_id", properties.clientId())
                .queryParam("scope", properties.scopes())
                .queryParam("permissions", properties.permissions())
                .queryParam("redirect_uri", properties.redirectUri())
                .build()
                .toUriString();
        log.info("Discord install url built userEmail={}", input.userEmail());
        return new Output(url);
    }
}

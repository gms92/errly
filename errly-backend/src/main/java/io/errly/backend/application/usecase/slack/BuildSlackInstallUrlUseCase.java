package io.errly.backend.application.usecase.slack;

import io.errly.backend.infrastructure.slack.SlackProperties;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

@Component
public class BuildSlackInstallUrlUseCase {

    private final SlackProperties properties;

    public BuildSlackInstallUrlUseCase(SlackProperties properties) {
        this.properties = properties;
    }

    public record Input(String userEmail) {}
    public record Output(String url) {}

    public Output execute(Input input) {
        String url = UriComponentsBuilder
                .fromUriString("https://slack.com/oauth/v2/authorize")
                .queryParam("client_id", properties.clientId())
                .queryParam("scope", properties.scopes())
                .queryParam("redirect_uri", properties.redirectUri())
                .build()
                .toUriString();
        return new Output(url);
    }
}

package io.errly.backend.application.usecase.slack;

import io.errly.backend.infrastructure.slack.SlackProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

@Component
public class BuildSlackInstallUrlUseCase {

    private static final Logger log = LoggerFactory.getLogger(BuildSlackInstallUrlUseCase.class);

    private final SlackProperties properties;

    public BuildSlackInstallUrlUseCase(SlackProperties properties) {
        this.properties = properties;
    }

    public record Input(String userEmail) {}
    public record Output(String url) {}

    public Output execute(Input input) {
        log.info("Building Slack install url userEmail={} redirectUri={} scopes={}",
                input.userEmail(), properties.redirectUri(), properties.scopes());
        String url = UriComponentsBuilder
                .fromUriString("https://slack.com/oauth/v2/authorize")
                .queryParam("client_id", properties.clientId())
                .queryParam("scope", properties.scopes())
                .queryParam("redirect_uri", properties.redirectUri())
                .build()
                .toUriString();
        log.info("Slack install url built userEmail={}", input.userEmail());
        return new Output(url);
    }
}

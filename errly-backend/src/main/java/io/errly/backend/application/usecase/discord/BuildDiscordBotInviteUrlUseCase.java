package io.errly.backend.application.usecase.discord;

import io.errly.backend.infrastructure.discord.DiscordProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

@Component
public class BuildDiscordBotInviteUrlUseCase {

    private static final Logger log = LoggerFactory.getLogger(BuildDiscordBotInviteUrlUseCase.class);

    private final DiscordProperties properties;

    public BuildDiscordBotInviteUrlUseCase(DiscordProperties properties) {
        this.properties = properties;
    }

    public record Input(String userEmail, String guildId) {}
    public record Output(String url) {}

    public Output execute(Input input) {
        log.info("Building Discord bot invite url userEmail={} guildId={} permissions={}",
                input.userEmail(), input.guildId(), properties.permissions());
        String url = UriComponentsBuilder
                .fromUriString("https://discord.com/oauth2/authorize")
                .queryParam("client_id", properties.clientId())
                .queryParam("scope", "bot")
                .queryParam("permissions", properties.permissions())
                .queryParam("guild_id", input.guildId())
                .queryParam("disable_guild_select", "true")
                .build()
                .toUriString();
        log.info("Discord bot invite url built userEmail={} guildId={}", input.userEmail(), input.guildId());
        return new Output(url);
    }
}

package io.errly.backend.boundaries;

import io.errly.backend.application.usecase.discord.BuildDiscordInstallUrlUseCase;
import io.errly.backend.application.usecase.discord.BuildDiscordBotInviteUrlUseCase;
import io.errly.backend.application.usecase.discord.DisconnectDiscordConnectionUseCase;
import io.errly.backend.application.usecase.discord.GetDiscordConnectionSummaryUseCase;
import io.errly.backend.application.usecase.discord.HandleDiscordOAuthCallbackUseCase;
import io.errly.backend.application.usecase.discord.ListDiscordChannelsUseCase;
import io.errly.backend.application.usecase.discord.ListDiscordGuildsUseCase;
import jakarta.servlet.http.HttpSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.view.RedirectView;

import java.security.Principal;
import java.util.List;

@Controller
@RequestMapping("/discord")
public class DiscordIntegrationBoundary {

    private static final Logger log = LoggerFactory.getLogger(DiscordIntegrationBoundary.class);
    static final String SESSION_PROJECT_ID_KEY = "ERRLY_DISCORD_PROJECT_ID";

    private final BuildDiscordInstallUrlUseCase buildDiscordInstallUrlUseCase;
    private final BuildDiscordBotInviteUrlUseCase buildDiscordBotInviteUrlUseCase;
    private final HandleDiscordOAuthCallbackUseCase handleDiscordOAuthCallbackUseCase;
    private final ListDiscordGuildsUseCase listDiscordGuildsUseCase;
    private final ListDiscordChannelsUseCase listDiscordChannelsUseCase;
    private final DisconnectDiscordConnectionUseCase disconnectDiscordConnectionUseCase;
    private final GetDiscordConnectionSummaryUseCase getDiscordConnectionSummaryUseCase;

    public DiscordIntegrationBoundary(BuildDiscordInstallUrlUseCase buildDiscordInstallUrlUseCase,
                                      BuildDiscordBotInviteUrlUseCase buildDiscordBotInviteUrlUseCase,
                                      HandleDiscordOAuthCallbackUseCase handleDiscordOAuthCallbackUseCase,
                                      ListDiscordGuildsUseCase listDiscordGuildsUseCase,
                                      ListDiscordChannelsUseCase listDiscordChannelsUseCase,
                                      DisconnectDiscordConnectionUseCase disconnectDiscordConnectionUseCase,
                                      GetDiscordConnectionSummaryUseCase getDiscordConnectionSummaryUseCase) {
        this.buildDiscordInstallUrlUseCase = buildDiscordInstallUrlUseCase;
        this.buildDiscordBotInviteUrlUseCase = buildDiscordBotInviteUrlUseCase;
        this.handleDiscordOAuthCallbackUseCase = handleDiscordOAuthCallbackUseCase;
        this.listDiscordGuildsUseCase = listDiscordGuildsUseCase;
        this.listDiscordChannelsUseCase = listDiscordChannelsUseCase;
        this.disconnectDiscordConnectionUseCase = disconnectDiscordConnectionUseCase;
        this.getDiscordConnectionSummaryUseCase = getDiscordConnectionSummaryUseCase;
    }

    @GetMapping("/connect")
    public RedirectView connect(@RequestParam(required = false) String projectId,
                                Principal principal,
                                HttpSession session) {
        log.info("event=integration.connect.started provider=discord userEmail={} projectId={}",
                principal.getName(), projectId);
        if (projectId != null && !projectId.isBlank()) {
            session.setAttribute(SESSION_PROJECT_ID_KEY, projectId);
        }
        BuildDiscordInstallUrlUseCase.Output output = buildDiscordInstallUrlUseCase.execute(
                new BuildDiscordInstallUrlUseCase.Input(principal.getName())
        );
        log.info("event=integration.connect.redirect_prepared provider=discord userEmail={} projectId={}",
                principal.getName(), projectId);
        return new RedirectView(output.url());
    }

    @GetMapping("/oauth/callback")
    public RedirectView callback(@RequestParam String code,
                                 @RequestParam(required = false) String projectId,
                                 Principal principal,
                                 HttpSession session) {
        log.info("event=integration.oauth.callback.received provider=discord userEmail={} codePresent={} projectId={}",
                principal.getName(), !code.isBlank(), projectId);
        handleDiscordOAuthCallbackUseCase.execute(new HandleDiscordOAuthCallbackUseCase.Input(principal.getName(), code));
        String resolvedProjectId = projectId != null && !projectId.isBlank()
                ? projectId
                : (String) session.getAttribute(SESSION_PROJECT_ID_KEY);
        session.removeAttribute(SESSION_PROJECT_ID_KEY);
        String redirectPath = resolvedProjectId != null && !resolvedProjectId.isBlank()
                ? "/projects/" + resolvedProjectId + "/settings"
                : "/dashboard";
        log.info("event=integration.oauth.completed provider=discord userEmail={} redirectPath={}",
                principal.getName(), redirectPath);
        return new RedirectView(redirectPath);
    }

    @GetMapping("/connection")
    public ResponseEntity<DiscordConnectionResponse> connection(Principal principal) {
        log.info("event=integration.summary.requested provider=discord userEmail={}", principal.getName());
        GetDiscordConnectionSummaryUseCase.Output output = getDiscordConnectionSummaryUseCase.execute(
                new GetDiscordConnectionSummaryUseCase.Input(principal.getName())
        );
        if (output == null) {
            log.info("event=integration.summary.not_found provider=discord userEmail={}", principal.getName());
            return ResponseEntity.notFound().build();
        }
        log.info("event=integration.summary.resolved provider=discord userEmail={} discordUserId={} username={}",
                principal.getName(), output.discordUserId(), output.username());
        return ResponseEntity.ok(new DiscordConnectionResponse(output.discordUserId(), output.username()));
    }

    @GetMapping("/guilds")
    public ResponseEntity<List<DiscordGuildResponse>> guilds(Principal principal) {
        log.info("event=integration.destinations.requested provider=discord type=guilds userEmail={}", principal.getName());
        ListDiscordGuildsUseCase.Output output = listDiscordGuildsUseCase.execute(
                new ListDiscordGuildsUseCase.Input(principal.getName())
        );
        List<DiscordGuildResponse> guilds = output.guilds().stream()
                .map(guild -> new DiscordGuildResponse(guild.id(), guild.name()))
                .toList();
        log.info("event=integration.destinations.listed provider=discord type=guilds userEmail={} guildCount={}",
                principal.getName(), guilds.size());
        return ResponseEntity.ok(guilds);
    }

    @GetMapping("/channels")
    public ResponseEntity<?> channels(@RequestParam String guildId, Principal principal) {
        log.info("event=integration.destinations.requested provider=discord type=channels userEmail={} guildId={}",
                principal.getName(), guildId);
        try {
            ListDiscordChannelsUseCase.Output output = listDiscordChannelsUseCase.execute(
                    new ListDiscordChannelsUseCase.Input(principal.getName(), guildId)
            );
            List<DiscordChannelResponse> channels = output.channels().stream()
                    .map(channel -> new DiscordChannelResponse(channel.id(), channel.name()))
                    .toList();
            log.info("event=integration.destinations.listed provider=discord type=channels userEmail={} guildId={} channelCount={}",
                    principal.getName(), guildId, channels.size());
            return ResponseEntity.ok(channels);
        } catch (IllegalStateException e) {
            String inviteUrl = buildDiscordBotInviteUrlUseCase.execute(
                    new BuildDiscordBotInviteUrlUseCase.Input(principal.getName(), guildId)
            ).url();
            log.warn("event=integration.request.rejected provider=discord type=channels userEmail={} guildId={} reason={} invitePrepared=true",
                    principal.getName(), guildId, e.getMessage());
            return ResponseEntity.status(403).body(new DiscordChannelErrorResponse(e.getMessage(), inviteUrl));
        }
    }

    @GetMapping("/bot/invite")
    public RedirectView inviteBot(@RequestParam String guildId, Principal principal) {
        log.info("event=integration.connect.started provider=discord_bot userEmail={} guildId={}",
                principal.getName(), guildId);
        BuildDiscordBotInviteUrlUseCase.Output output = buildDiscordBotInviteUrlUseCase.execute(
                new BuildDiscordBotInviteUrlUseCase.Input(principal.getName(), guildId)
        );
        log.info("event=integration.connect.redirect_prepared provider=discord_bot userEmail={} guildId={}",
                principal.getName(), guildId);
        return new RedirectView(output.url());
    }

    @DeleteMapping("/connection")
    public ResponseEntity<Void> disconnect(Principal principal) {
        log.info("event=integration.disconnect.started provider=discord userEmail={}", principal.getName());
        disconnectDiscordConnectionUseCase.execute(new DisconnectDiscordConnectionUseCase.Input(principal.getName()));
        log.info("event=integration.disconnect.completed provider=discord userEmail={}", principal.getName());
        return ResponseEntity.noContent().build();
    }

    public record DiscordConnectionResponse(String discordUserId, String username) {}
    public record DiscordGuildResponse(String id, String name) {}
    public record DiscordChannelResponse(String id, String name) {}
    public record DiscordChannelErrorResponse(String message, String botInviteUrl) {}
}

package io.errly.backend.boundaries;

import io.errly.backend.application.usecase.discord.BuildDiscordInstallUrlUseCase;
import io.errly.backend.application.usecase.discord.DisconnectDiscordConnectionUseCase;
import io.errly.backend.application.usecase.discord.GetDiscordConnectionSummaryUseCase;
import io.errly.backend.application.usecase.discord.HandleDiscordOAuthCallbackUseCase;
import io.errly.backend.application.usecase.discord.ListDiscordChannelsUseCase;
import io.errly.backend.application.usecase.discord.ListDiscordGuildsUseCase;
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

    private final BuildDiscordInstallUrlUseCase buildDiscordInstallUrlUseCase;
    private final HandleDiscordOAuthCallbackUseCase handleDiscordOAuthCallbackUseCase;
    private final ListDiscordGuildsUseCase listDiscordGuildsUseCase;
    private final ListDiscordChannelsUseCase listDiscordChannelsUseCase;
    private final DisconnectDiscordConnectionUseCase disconnectDiscordConnectionUseCase;
    private final GetDiscordConnectionSummaryUseCase getDiscordConnectionSummaryUseCase;

    public DiscordIntegrationBoundary(BuildDiscordInstallUrlUseCase buildDiscordInstallUrlUseCase,
                                      HandleDiscordOAuthCallbackUseCase handleDiscordOAuthCallbackUseCase,
                                      ListDiscordGuildsUseCase listDiscordGuildsUseCase,
                                      ListDiscordChannelsUseCase listDiscordChannelsUseCase,
                                      DisconnectDiscordConnectionUseCase disconnectDiscordConnectionUseCase,
                                      GetDiscordConnectionSummaryUseCase getDiscordConnectionSummaryUseCase) {
        this.buildDiscordInstallUrlUseCase = buildDiscordInstallUrlUseCase;
        this.handleDiscordOAuthCallbackUseCase = handleDiscordOAuthCallbackUseCase;
        this.listDiscordGuildsUseCase = listDiscordGuildsUseCase;
        this.listDiscordChannelsUseCase = listDiscordChannelsUseCase;
        this.disconnectDiscordConnectionUseCase = disconnectDiscordConnectionUseCase;
        this.getDiscordConnectionSummaryUseCase = getDiscordConnectionSummaryUseCase;
    }

    @GetMapping("/connect")
    public RedirectView connect(Principal principal) {
        BuildDiscordInstallUrlUseCase.Output output = buildDiscordInstallUrlUseCase.execute(
                new BuildDiscordInstallUrlUseCase.Input(principal.getName())
        );
        return new RedirectView(output.url());
    }

    @GetMapping("/oauth/callback")
    public RedirectView callback(@RequestParam String code, Principal principal) {
        handleDiscordOAuthCallbackUseCase.execute(new HandleDiscordOAuthCallbackUseCase.Input(principal.getName(), code));
        return new RedirectView("/dashboard");
    }

    @GetMapping("/connection")
    public ResponseEntity<DiscordConnectionResponse> connection(Principal principal) {
        GetDiscordConnectionSummaryUseCase.Output output = getDiscordConnectionSummaryUseCase.execute(
                new GetDiscordConnectionSummaryUseCase.Input(principal.getName())
        );
        if (output == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(new DiscordConnectionResponse(output.discordUserId(), output.username()));
    }

    @GetMapping("/guilds")
    public ResponseEntity<List<DiscordGuildResponse>> guilds(Principal principal) {
        ListDiscordGuildsUseCase.Output output = listDiscordGuildsUseCase.execute(
                new ListDiscordGuildsUseCase.Input(principal.getName())
        );
        List<DiscordGuildResponse> guilds = output.guilds().stream()
                .map(guild -> new DiscordGuildResponse(guild.id(), guild.name()))
                .toList();
        return ResponseEntity.ok(guilds);
    }

    @GetMapping("/channels")
    public ResponseEntity<List<DiscordChannelResponse>> channels(@RequestParam String guildId, Principal principal) {
        ListDiscordChannelsUseCase.Output output = listDiscordChannelsUseCase.execute(
                new ListDiscordChannelsUseCase.Input(principal.getName(), guildId)
        );
        List<DiscordChannelResponse> channels = output.channels().stream()
                .map(channel -> new DiscordChannelResponse(channel.id(), channel.name()))
                .toList();
        return ResponseEntity.ok(channels);
    }

    @DeleteMapping("/connection")
    public ResponseEntity<Void> disconnect(Principal principal) {
        disconnectDiscordConnectionUseCase.execute(new DisconnectDiscordConnectionUseCase.Input(principal.getName()));
        return ResponseEntity.noContent().build();
    }

    public record DiscordConnectionResponse(String discordUserId, String username) {}
    public record DiscordGuildResponse(String id, String name) {}
    public record DiscordChannelResponse(String id, String name) {}
}

package io.errly.backend.boundaries;

import io.errly.backend.application.usecase.slack.BuildSlackInstallUrlUseCase;
import io.errly.backend.application.usecase.slack.DisconnectSlackWorkspaceUseCase;
import io.errly.backend.application.usecase.slack.GetSlackWorkspaceSummaryUseCase;
import io.errly.backend.application.usecase.slack.HandleSlackOAuthCallbackUseCase;
import io.errly.backend.application.usecase.slack.ListSlackChannelsUseCase;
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
@RequestMapping("/slack")
public class SlackIntegrationBoundary {

    private final BuildSlackInstallUrlUseCase buildSlackInstallUrlUseCase;
    private final HandleSlackOAuthCallbackUseCase handleSlackOAuthCallbackUseCase;
    private final ListSlackChannelsUseCase listSlackChannelsUseCase;
    private final DisconnectSlackWorkspaceUseCase disconnectSlackWorkspaceUseCase;
    private final GetSlackWorkspaceSummaryUseCase getSlackWorkspaceSummaryUseCase;

    public SlackIntegrationBoundary(BuildSlackInstallUrlUseCase buildSlackInstallUrlUseCase,
                                    HandleSlackOAuthCallbackUseCase handleSlackOAuthCallbackUseCase,
                                    ListSlackChannelsUseCase listSlackChannelsUseCase,
                                    DisconnectSlackWorkspaceUseCase disconnectSlackWorkspaceUseCase,
                                    GetSlackWorkspaceSummaryUseCase getSlackWorkspaceSummaryUseCase) {
        this.buildSlackInstallUrlUseCase = buildSlackInstallUrlUseCase;
        this.handleSlackOAuthCallbackUseCase = handleSlackOAuthCallbackUseCase;
        this.listSlackChannelsUseCase = listSlackChannelsUseCase;
        this.disconnectSlackWorkspaceUseCase = disconnectSlackWorkspaceUseCase;
        this.getSlackWorkspaceSummaryUseCase = getSlackWorkspaceSummaryUseCase;
    }

    @GetMapping("/connect")
    public RedirectView connect(Principal principal) {
        BuildSlackInstallUrlUseCase.Output output = buildSlackInstallUrlUseCase.execute(
                new BuildSlackInstallUrlUseCase.Input(principal.getName())
        );
        return new RedirectView(output.url());
    }

    @GetMapping("/oauth/callback")
    public RedirectView callback(@RequestParam String code, Principal principal) {
        handleSlackOAuthCallbackUseCase.execute(new HandleSlackOAuthCallbackUseCase.Input(principal.getName(), code));
        return new RedirectView("/dashboard");
    }

    @GetMapping("/workspace")
    public ResponseEntity<SlackWorkspaceResponse> workspace(Principal principal) {
        GetSlackWorkspaceSummaryUseCase.Output output = getSlackWorkspaceSummaryUseCase.execute(
                new GetSlackWorkspaceSummaryUseCase.Input(principal.getName())
        );
        if (output == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(new SlackWorkspaceResponse(output.teamId(), output.teamName()));
    }

    @GetMapping("/channels")
    public ResponseEntity<List<SlackChannelResponse>> channels(Principal principal) {
        ListSlackChannelsUseCase.Output output = listSlackChannelsUseCase.execute(
                new ListSlackChannelsUseCase.Input(principal.getName())
        );
        List<SlackChannelResponse> channels = output.channels().stream()
                .map(channel -> new SlackChannelResponse(channel.id(), channel.name()))
                .toList();
        return ResponseEntity.ok(channels);
    }

    @DeleteMapping("/workspace")
    public ResponseEntity<Void> disconnect(Principal principal) {
        disconnectSlackWorkspaceUseCase.execute(new DisconnectSlackWorkspaceUseCase.Input(principal.getName()));
        return ResponseEntity.noContent().build();
    }
}

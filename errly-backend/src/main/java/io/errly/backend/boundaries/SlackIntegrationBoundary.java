package io.errly.backend.boundaries;

import io.errly.backend.application.usecase.slack.BuildSlackInstallUrlUseCase;
import io.errly.backend.application.usecase.slack.DisconnectSlackWorkspaceUseCase;
import io.errly.backend.application.usecase.slack.GetSlackWorkspaceSummaryUseCase;
import io.errly.backend.application.usecase.slack.HandleSlackOAuthCallbackUseCase;
import io.errly.backend.application.usecase.slack.ListSlackChannelsUseCase;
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
@RequestMapping("/slack")
public class SlackIntegrationBoundary {

    private static final Logger log = LoggerFactory.getLogger(SlackIntegrationBoundary.class);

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
        log.info("Slack connect requested userEmail={}", principal.getName());
        BuildSlackInstallUrlUseCase.Output output = buildSlackInstallUrlUseCase.execute(
                new BuildSlackInstallUrlUseCase.Input(principal.getName())
        );
        log.info("Slack connect redirect prepared userEmail={}", principal.getName());
        return new RedirectView(output.url());
    }

    @GetMapping("/oauth/callback")
    public RedirectView callback(@RequestParam String code, Principal principal) {
        log.info("Slack oauth callback received userEmail={} codePresent={}", principal.getName(), !code.isBlank());
        handleSlackOAuthCallbackUseCase.execute(new HandleSlackOAuthCallbackUseCase.Input(principal.getName(), code));
        log.info("Slack oauth callback handled successfully userEmail={}", principal.getName());
        return new RedirectView("/dashboard");
    }

    @GetMapping("/workspace")
    public ResponseEntity<SlackWorkspaceResponse> workspace(Principal principal) {
        log.info("Slack workspace summary requested userEmail={}", principal.getName());
        GetSlackWorkspaceSummaryUseCase.Output output = getSlackWorkspaceSummaryUseCase.execute(
                new GetSlackWorkspaceSummaryUseCase.Input(principal.getName())
        );
        if (output == null) {
            log.info("Slack workspace summary not found userEmail={}", principal.getName());
            return ResponseEntity.notFound().build();
        }
        log.info("Slack workspace summary resolved userEmail={} teamId={} teamName={}",
                principal.getName(), output.teamId(), output.teamName());
        return ResponseEntity.ok(new SlackWorkspaceResponse(output.teamId(), output.teamName()));
    }

    @GetMapping("/channels")
    public ResponseEntity<List<SlackChannelResponse>> channels(Principal principal) {
        log.info("Slack channel listing requested userEmail={}", principal.getName());
        ListSlackChannelsUseCase.Output output = listSlackChannelsUseCase.execute(
                new ListSlackChannelsUseCase.Input(principal.getName())
        );
        List<SlackChannelResponse> channels = output.channels().stream()
                .map(channel -> new SlackChannelResponse(channel.id(), channel.name()))
                .toList();
        log.info("Slack channel listing completed userEmail={} channelCount={}", principal.getName(), channels.size());
        return ResponseEntity.ok(channels);
    }

    @DeleteMapping("/workspace")
    public ResponseEntity<Void> disconnect(Principal principal) {
        log.info("Slack disconnect requested userEmail={}", principal.getName());
        disconnectSlackWorkspaceUseCase.execute(new DisconnectSlackWorkspaceUseCase.Input(principal.getName()));
        log.info("Slack disconnect completed userEmail={}", principal.getName());
        return ResponseEntity.noContent().build();
    }
}

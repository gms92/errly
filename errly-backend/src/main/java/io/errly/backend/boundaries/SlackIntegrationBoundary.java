package io.errly.backend.boundaries;

import io.errly.backend.application.usecase.slack.BuildSlackInstallUrlUseCase;
import io.errly.backend.application.usecase.slack.DisconnectSlackWorkspaceUseCase;
import io.errly.backend.application.usecase.slack.GetSlackWorkspaceSummaryUseCase;
import io.errly.backend.application.usecase.slack.HandleSlackOAuthCallbackUseCase;
import io.errly.backend.application.usecase.slack.ListSlackChannelsUseCase;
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
@RequestMapping("/slack")
public class SlackIntegrationBoundary {

    private static final Logger log = LoggerFactory.getLogger(SlackIntegrationBoundary.class);
    static final String SESSION_PROJECT_ID_KEY = "ERRLY_SLACK_PROJECT_ID";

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
    public RedirectView connect(@RequestParam(required = false) String projectId,
                                Principal principal,
                                HttpSession session) {
        log.info("event=integration.connect.started provider=slack userEmail={} projectId={}",
                principal.getName(), projectId);
        if (projectId != null && !projectId.isBlank()) {
            session.setAttribute(SESSION_PROJECT_ID_KEY, projectId);
        }
        BuildSlackInstallUrlUseCase.Output output = buildSlackInstallUrlUseCase.execute(
                new BuildSlackInstallUrlUseCase.Input(principal.getName())
        );
        log.info("event=integration.connect.redirect_prepared provider=slack userEmail={} projectId={}",
                principal.getName(), projectId);
        return new RedirectView(output.url());
    }

    @GetMapping("/oauth/callback")
    public RedirectView callback(@RequestParam String code,
                                 @RequestParam(required = false) String projectId,
                                 Principal principal,
                                 HttpSession session) {
        log.info("event=integration.oauth.callback.received provider=slack userEmail={} codePresent={} projectId={}",
                principal.getName(), !code.isBlank(), projectId);
        handleSlackOAuthCallbackUseCase.execute(new HandleSlackOAuthCallbackUseCase.Input(principal.getName(), code));
        String resolvedProjectId = projectId != null && !projectId.isBlank()
                ? projectId
                : (String) session.getAttribute(SESSION_PROJECT_ID_KEY);
        session.removeAttribute(SESSION_PROJECT_ID_KEY);
        String redirectPath = resolvedProjectId != null && !resolvedProjectId.isBlank()
                ? "/projects/" + resolvedProjectId + "/settings"
                : "/dashboard";
        log.info("event=integration.oauth.completed provider=slack userEmail={} redirectPath={}",
                principal.getName(), redirectPath);
        return new RedirectView(redirectPath);
    }

    @GetMapping("/workspace")
    public ResponseEntity<SlackWorkspaceResponse> workspace(Principal principal) {
        log.info("event=integration.summary.requested provider=slack userEmail={}", principal.getName());
        GetSlackWorkspaceSummaryUseCase.Output output = getSlackWorkspaceSummaryUseCase.execute(
                new GetSlackWorkspaceSummaryUseCase.Input(principal.getName())
        );
        if (output == null) {
            log.info("event=integration.summary.not_found provider=slack userEmail={}", principal.getName());
            return ResponseEntity.notFound().build();
        }
        log.info("event=integration.summary.resolved provider=slack userEmail={} teamId={} teamName={}",
                principal.getName(), output.teamId(), output.teamName());
        return ResponseEntity.ok(new SlackWorkspaceResponse(output.teamId(), output.teamName()));
    }

    @GetMapping("/channels")
    public ResponseEntity<List<SlackChannelResponse>> channels(Principal principal) {
        log.info("event=integration.destinations.requested provider=slack userEmail={}", principal.getName());
        ListSlackChannelsUseCase.Output output = listSlackChannelsUseCase.execute(
                new ListSlackChannelsUseCase.Input(principal.getName())
        );
        List<SlackChannelResponse> channels = output.channels().stream()
                .map(channel -> new SlackChannelResponse(channel.id(), channel.name()))
                .toList();
        log.info("event=integration.destinations.listed provider=slack userEmail={} channelCount={}",
                principal.getName(), channels.size());
        return ResponseEntity.ok(channels);
    }

    @DeleteMapping("/workspace")
    public ResponseEntity<Void> disconnect(Principal principal) {
        log.info("event=integration.disconnect.started provider=slack userEmail={}", principal.getName());
        disconnectSlackWorkspaceUseCase.execute(new DisconnectSlackWorkspaceUseCase.Input(principal.getName()));
        log.info("event=integration.disconnect.completed provider=slack userEmail={}", principal.getName());
        return ResponseEntity.noContent().build();
    }
}

package io.errly.backend.boundaries;

import io.errly.backend.application.usecase.telegram.DisconnectTelegramConnectionUseCase;
import io.errly.backend.application.usecase.telegram.GetTelegramConnectionSummaryUseCase;
import io.errly.backend.application.usecase.telegram.ListTelegramDestinationsUseCase;
import io.errly.backend.domain.port.UserRepositoryPort;
import io.errly.backend.infrastructure.telegram.TelegramProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.view.RedirectView;

import java.security.Principal;
import java.util.List;

@Controller
@RequestMapping("/telegram")
public class TelegramIntegrationBoundary {

    private static final Logger log = LoggerFactory.getLogger(TelegramIntegrationBoundary.class);

    private final TelegramProperties telegramProperties;
    private final UserRepositoryPort userRepository;
    private final DisconnectTelegramConnectionUseCase disconnectTelegramConnectionUseCase;
    private final GetTelegramConnectionSummaryUseCase getTelegramConnectionSummaryUseCase;
    private final ListTelegramDestinationsUseCase listTelegramDestinationsUseCase;

    public TelegramIntegrationBoundary(TelegramProperties telegramProperties,
                                       UserRepositoryPort userRepository,
                                       DisconnectTelegramConnectionUseCase disconnectTelegramConnectionUseCase,
                                       GetTelegramConnectionSummaryUseCase getTelegramConnectionSummaryUseCase,
                                       ListTelegramDestinationsUseCase listTelegramDestinationsUseCase) {
        this.telegramProperties = telegramProperties;
        this.userRepository = userRepository;
        this.disconnectTelegramConnectionUseCase = disconnectTelegramConnectionUseCase;
        this.getTelegramConnectionSummaryUseCase = getTelegramConnectionSummaryUseCase;
        this.listTelegramDestinationsUseCase = listTelegramDestinationsUseCase;
    }

    @GetMapping("/connect")
    public RedirectView connect(@RequestParam(required = false) String projectId,
                                Principal principal) {
        if (!telegramProperties.enabled()) {
            String redirectPath = projectId != null && !projectId.isBlank()
                    ? "/projects/" + projectId + "/settings?telegram_disabled"
                    : "/dashboard?telegram_disabled";
            log.warn("event=integration.request.rejected provider=telegram userEmail={} projectId={} reason=integration_disabled redirectPath={}",
                    principal.getName(), projectId, redirectPath);
            return new RedirectView(redirectPath);
        }
        String botUsername = telegramProperties.botUsername();
        if (botUsername == null || botUsername.isBlank()) {
            String redirectPath = projectId != null && !projectId.isBlank()
                    ? "/projects/" + projectId + "/settings?telegram_connect_unavailable"
                    : "/dashboard?telegram_connect_unavailable";
            log.warn("event=integration.request.rejected provider=telegram userEmail={} projectId={} reason=missing_bot_username redirectPath={}",
                    principal.getName(), projectId, redirectPath);
            return new RedirectView(redirectPath);
        }
        String userId = userRepository.findByEmail(principal.getName()).orElseThrow().getId();
        String redirectUrl = "https://t.me/" + botUsername + "?start=errly-connect-" + userId;
        log.info("event=integration.connect.redirect_prepared provider=telegram userId={} userEmail={} projectId={} redirectUrl={}",
                userId, principal.getName(), projectId, redirectUrl);
        return new RedirectView(redirectUrl);
    }

    @GetMapping("/connection")
    public ResponseEntity<TelegramConnectionResponse> connection(Principal principal) {
        ResponseEntity<TelegramConnectionResponse> disabled = unavailableIfDisabled(principal);
        if (disabled != null) {
            return disabled;
        }
        log.info("event=integration.summary.requested provider=telegram userEmail={}", principal.getName());
        GetTelegramConnectionSummaryUseCase.Output output = getTelegramConnectionSummaryUseCase.execute(
                new GetTelegramConnectionSummaryUseCase.Input(principal.getName())
        );
        if (output == null) {
            log.info("event=integration.summary.not_found provider=telegram userEmail={}", principal.getName());
            return ResponseEntity.notFound().build();
        }
        log.info("event=integration.summary.resolved provider=telegram userEmail={} telegramUserId={} username={}",
                principal.getName(), output.telegramUserId(), output.telegramUsername());
        return ResponseEntity.ok(new TelegramConnectionResponse(output.telegramUserId(), output.telegramUsername()));
    }

    @GetMapping("/destinations")
    public ResponseEntity<List<TelegramDestinationResponse>> destinations(Principal principal) {
        ResponseEntity<List<TelegramDestinationResponse>> disabled = unavailableIfDisabled(principal);
        if (disabled != null) {
            return disabled;
        }
        log.info("event=integration.destinations.requested provider=telegram userEmail={}", principal.getName());
        ListTelegramDestinationsUseCase.Output output = listTelegramDestinationsUseCase.execute(
                new ListTelegramDestinationsUseCase.Input(principal.getName())
        );
        List<TelegramDestinationResponse> destinations = output.destinations().stream()
                .map(destination -> new TelegramDestinationResponse(destination.id(), destination.title(), destination.type()))
                .toList();
        log.info("event=integration.destinations.listed provider=telegram userEmail={} destinationCount={}",
                principal.getName(), destinations.size());
        return ResponseEntity.ok(destinations);
    }

    @DeleteMapping("/connection")
    public ResponseEntity<Void> disconnect(Principal principal) {
        ResponseEntity<Void> disabled = unavailableIfDisabled(principal);
        if (disabled != null) {
            return disabled;
        }
        log.info("event=integration.disconnect.started provider=telegram userEmail={}", principal.getName());
        disconnectTelegramConnectionUseCase.execute(new DisconnectTelegramConnectionUseCase.Input(principal.getName()));
        log.info("event=integration.disconnect.completed provider=telegram userEmail={}", principal.getName());
        return ResponseEntity.noContent().build();
    }

    private <T> ResponseEntity<T> unavailableIfDisabled(Principal principal) {
        if (telegramProperties.enabled()) {
            return null;
        }
        log.warn("event=integration.request.rejected provider=telegram userEmail={} reason=integration_disabled",
                principal.getName());
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).build();
    }

    public record TelegramConnectionResponse(String telegramUserId, String telegramUsername) {}
    public record TelegramDestinationResponse(String id, String title, String type) {}
}

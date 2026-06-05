package io.errly.backend.boundaries;

import io.errly.backend.application.usecase.telegram.ConnectTelegramUseCase;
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
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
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
    private final ConnectTelegramUseCase connectTelegramUseCase;
    private final DisconnectTelegramConnectionUseCase disconnectTelegramConnectionUseCase;
    private final GetTelegramConnectionSummaryUseCase getTelegramConnectionSummaryUseCase;
    private final ListTelegramDestinationsUseCase listTelegramDestinationsUseCase;

    public TelegramIntegrationBoundary(TelegramProperties telegramProperties,
                                       UserRepositoryPort userRepository,
                                       ConnectTelegramUseCase connectTelegramUseCase,
                                       DisconnectTelegramConnectionUseCase disconnectTelegramConnectionUseCase,
                                       GetTelegramConnectionSummaryUseCase getTelegramConnectionSummaryUseCase,
                                       ListTelegramDestinationsUseCase listTelegramDestinationsUseCase) {
        this.telegramProperties = telegramProperties;
        this.userRepository = userRepository;
        this.connectTelegramUseCase = connectTelegramUseCase;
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
            log.info("Telegram connect redirect skipped userEmail={} projectId={} reason=integration_disabled redirectPath={}",
                    principal.getName(), projectId, redirectPath);
            return new RedirectView(redirectPath);
        }
        String botUsername = telegramProperties.botUsername();
        if (botUsername == null || botUsername.isBlank()) {
            String redirectPath = projectId != null && !projectId.isBlank()
                    ? "/projects/" + projectId + "/settings?telegram_connect_unavailable"
                    : "/dashboard?telegram_connect_unavailable";
            log.info("Telegram connect redirect unavailable userEmail={} projectId={} reason=missing_bot_username redirectPath={}",
                    principal.getName(), projectId, redirectPath);
            return new RedirectView(redirectPath);
        }
        String userId = userRepository.findByEmail(principal.getName()).orElseThrow().getId();
        String redirectUrl = "https://t.me/" + botUsername + "?start=errly-connect-" + userId;
        log.info("Telegram connect redirect prepared userEmail={} projectId={} redirectUrl={}",
                principal.getName(), projectId, redirectUrl);
        return new RedirectView(redirectUrl);
    }

    @GetMapping("/connection")
    public ResponseEntity<TelegramConnectionResponse> connection(Principal principal) {
        ResponseEntity<TelegramConnectionResponse> disabled = unavailableIfDisabled(principal);
        if (disabled != null) {
            return disabled;
        }
        log.info("Telegram connection summary requested userEmail={}", principal.getName());
        GetTelegramConnectionSummaryUseCase.Output output = getTelegramConnectionSummaryUseCase.execute(
                new GetTelegramConnectionSummaryUseCase.Input(principal.getName())
        );
        if (output == null) {
            log.info("Telegram connection summary not found userEmail={}", principal.getName());
            return ResponseEntity.notFound().build();
        }
        log.info("Telegram connection summary resolved userEmail={} telegramUserId={} username={}",
                principal.getName(), output.telegramUserId(), output.telegramUsername());
        return ResponseEntity.ok(new TelegramConnectionResponse(output.telegramUserId(), output.telegramUsername()));
    }

    @GetMapping("/destinations")
    public ResponseEntity<List<TelegramDestinationResponse>> destinations(Principal principal) {
        ResponseEntity<List<TelegramDestinationResponse>> disabled = unavailableIfDisabled(principal);
        if (disabled != null) {
            return disabled;
        }
        log.info("Telegram destination listing requested userEmail={}", principal.getName());
        ListTelegramDestinationsUseCase.Output output = listTelegramDestinationsUseCase.execute(
                new ListTelegramDestinationsUseCase.Input(principal.getName())
        );
        List<TelegramDestinationResponse> destinations = output.destinations().stream()
                .map(destination -> new TelegramDestinationResponse(destination.id(), destination.title(), destination.type()))
                .toList();
        log.info("Telegram destination listing completed userEmail={} destinationCount={}",
                principal.getName(), destinations.size());
        return ResponseEntity.ok(destinations);
    }

    @PostMapping("/connect")
    public ResponseEntity<Void> connect(@RequestBody ConnectTelegramRequest request, Principal principal) {
        ResponseEntity<Void> disabled = unavailableIfDisabled(principal);
        if (disabled != null) {
            return disabled;
        }
        log.info("Telegram connect requested userEmail={} telegramUserId={} username={}",
                principal.getName(), request.telegramUserId(), request.telegramUsername());
        connectTelegramUseCase.execute(new ConnectTelegramUseCase.Input(
                principal.getName(),
                request.telegramUserId(),
                request.telegramUsername()
        ));
        log.info("Telegram connect completed userEmail={} telegramUserId={}",
                principal.getName(), request.telegramUserId());
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/connection")
    public ResponseEntity<Void> disconnect(Principal principal) {
        ResponseEntity<Void> disabled = unavailableIfDisabled(principal);
        if (disabled != null) {
            return disabled;
        }
        log.info("Telegram disconnect requested userEmail={}", principal.getName());
        disconnectTelegramConnectionUseCase.execute(new DisconnectTelegramConnectionUseCase.Input(principal.getName()));
        log.info("Telegram disconnect completed userEmail={}", principal.getName());
        return ResponseEntity.noContent().build();
    }

    private <T> ResponseEntity<T> unavailableIfDisabled(Principal principal) {
        if (telegramProperties.enabled()) {
            return null;
        }
        log.info("Telegram request rejected because integration is disabled userEmail={}", principal.getName());
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).build();
    }

    public record ConnectTelegramRequest(String telegramUserId, String telegramUsername) {}
    public record TelegramConnectionResponse(String telegramUserId, String telegramUsername) {}
    public record TelegramDestinationResponse(String id, String title, String type) {}
}

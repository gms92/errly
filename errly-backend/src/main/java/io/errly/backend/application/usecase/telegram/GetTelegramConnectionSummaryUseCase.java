package io.errly.backend.application.usecase.telegram;

import io.errly.backend.domain.TelegramConnection;
import io.errly.backend.domain.User;
import io.errly.backend.domain.port.TelegramConnectionRepositoryPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import io.errly.backend.infrastructure.telegram.TelegramApiClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Instant;

@Component
public class GetTelegramConnectionSummaryUseCase {

    private static final Logger log = LoggerFactory.getLogger(GetTelegramConnectionSummaryUseCase.class);

    private final UserRepositoryPort userRepo;
    private final TelegramConnectionRepositoryPort repo;
    private final TelegramApiClient telegramApiClient;

    public GetTelegramConnectionSummaryUseCase(UserRepositoryPort userRepo,
                                               TelegramConnectionRepositoryPort repo,
                                               TelegramApiClient telegramApiClient) {
        this.userRepo = userRepo;
        this.repo = repo;
        this.telegramApiClient = telegramApiClient;
    }

    public record Input(String userEmail) {}
    public record Output(String telegramUserId, String telegramUsername) {}

    public Output execute(Input input) {
        log.info("Resolving Telegram connection summary userEmail={}", input.userEmail());
        User user = userRepo.findByEmail(input.userEmail()).orElseThrow();
        Output output = repo.findByUserId(user.getId())
                .map(connection -> new Output(connection.getTelegramUserId(), connection.getTelegramUsername()))
                .orElseGet(() -> synchronizeConnection(user));
        if (output == null) {
            log.info("Telegram connection summary missing userId={} userEmail={}", user.getId(), input.userEmail());
        } else {
            log.info("Telegram connection summary resolved userId={} telegramUserId={} username={}",
                    user.getId(), output.telegramUserId(), output.telegramUsername());
        }
        return output;
    }

    private Output synchronizeConnection(User user) {
        String connectToken = "errly-connect-" + user.getId();
        return telegramApiClient.findConnectionCandidate(connectToken)
                .map(candidate -> {
                    TelegramConnection connection = new TelegramConnection();
                    connection.setUserId(user.getId());
                    connection.setTelegramUserId(candidate.telegramUserId());
                    connection.setTelegramUsername(candidate.telegramUsername());
                    connection.setLastSeenChatId(candidate.privateChatId());
                    connection.setConnectedAt(Instant.now());
                    connection.setUpdatedAt(Instant.now());
                    repo.save(connection);
                    log.info("Telegram connection synchronized from bot start token userId={} telegramUserId={}",
                            user.getId(), candidate.telegramUserId());
                    return new Output(candidate.telegramUserId(), candidate.telegramUsername());
                })
                .orElse(null);
    }
}

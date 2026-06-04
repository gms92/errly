package io.errly.backend.application.usecase.telegram;

import io.errly.backend.domain.User;
import io.errly.backend.domain.port.TelegramConnectionRepositoryPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class GetTelegramConnectionSummaryUseCase {

    private static final Logger log = LoggerFactory.getLogger(GetTelegramConnectionSummaryUseCase.class);

    private final UserRepositoryPort userRepo;
    private final TelegramConnectionRepositoryPort repo;

    public GetTelegramConnectionSummaryUseCase(UserRepositoryPort userRepo,
                                               TelegramConnectionRepositoryPort repo) {
        this.userRepo = userRepo;
        this.repo = repo;
    }

    public record Input(String userEmail) {}
    public record Output(String telegramUserId, String telegramUsername) {}

    public Output execute(Input input) {
        log.info("Resolving Telegram connection summary userEmail={}", input.userEmail());
        User user = userRepo.findByEmail(input.userEmail()).orElseThrow();
        Output output = repo.findByUserId(user.getId())
                .map(connection -> new Output(connection.getTelegramUserId(), connection.getTelegramUsername()))
                .orElse(null);
        if (output == null) {
            log.info("Telegram connection summary missing userId={} userEmail={}", user.getId(), input.userEmail());
        } else {
            log.info("Telegram connection summary resolved userId={} telegramUserId={} username={}",
                    user.getId(), output.telegramUserId(), output.telegramUsername());
        }
        return output;
    }
}

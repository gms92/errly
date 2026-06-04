package io.errly.backend.application.usecase.telegram;

import io.errly.backend.domain.TelegramConnection;
import io.errly.backend.domain.User;
import io.errly.backend.domain.port.TelegramConnectionRepositoryPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Instant;

@Component
public class ConnectTelegramUseCase {

    private static final Logger log = LoggerFactory.getLogger(ConnectTelegramUseCase.class);

    private final UserRepositoryPort userRepo;
    private final TelegramConnectionRepositoryPort repo;

    public ConnectTelegramUseCase(UserRepositoryPort userRepo,
                                  TelegramConnectionRepositoryPort repo) {
        this.userRepo = userRepo;
        this.repo = repo;
    }

    public record Input(String userEmail, String telegramUserId, String telegramUsername) {}

    public void execute(Input input) {
        log.info("Connecting Telegram account userEmail={} telegramUserId={} username={}",
                input.userEmail(), input.telegramUserId(), input.telegramUsername());
        User user = userRepo.findByEmail(input.userEmail()).orElseThrow();
        TelegramConnection connection = repo.findByUserId(user.getId()).orElseGet(TelegramConnection::new);
        boolean existingConnection = connection.getId() != null;
        connection.setUserId(user.getId());
        connection.setTelegramUserId(input.telegramUserId());
        connection.setTelegramUsername(input.telegramUsername());
        if (connection.getConnectedAt() == null) {
            connection.setConnectedAt(Instant.now());
        }
        connection.setUpdatedAt(Instant.now());
        repo.save(connection);
        log.info("Telegram connection persisted userId={} telegramUserId={} existingConnection={}",
                user.getId(), input.telegramUserId(), existingConnection);
    }
}

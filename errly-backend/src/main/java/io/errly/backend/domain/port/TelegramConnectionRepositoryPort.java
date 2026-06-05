package io.errly.backend.domain.port;

import io.errly.backend.domain.TelegramConnection;

import java.util.Optional;

public interface TelegramConnectionRepositoryPort {
    TelegramConnection save(TelegramConnection connection);
    Optional<TelegramConnection> findByUserId(String userId);
    void deleteByUserId(String userId);
}

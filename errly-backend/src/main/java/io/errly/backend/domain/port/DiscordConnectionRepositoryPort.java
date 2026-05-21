package io.errly.backend.domain.port;

import io.errly.backend.domain.DiscordConnection;

import java.util.Optional;

public interface DiscordConnectionRepositoryPort {
    DiscordConnection save(DiscordConnection connection);
    Optional<DiscordConnection> findByUserId(String userId);
    void delete(DiscordConnection connection);
    void deleteByUserId(String userId);
}

package io.errly.backend.repository;

import io.errly.backend.domain.DiscordConnection;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface DiscordConnectionRepository extends JpaRepository<DiscordConnection, String> {
    Optional<DiscordConnection> findByUserId(String userId);

    void deleteByUserId(String userId);
}

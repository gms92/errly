package io.errly.backend.repository;

import io.errly.backend.domain.TelegramConnection;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

public interface TelegramConnectionRepository extends JpaRepository<TelegramConnection, String> {
    Optional<TelegramConnection> findByUserId(String userId);

    @Transactional
    void deleteByUserId(String userId);
}

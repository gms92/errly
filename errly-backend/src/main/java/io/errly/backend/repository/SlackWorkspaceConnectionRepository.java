package io.errly.backend.repository;

import io.errly.backend.domain.SlackWorkspaceConnection;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

public interface SlackWorkspaceConnectionRepository extends JpaRepository<SlackWorkspaceConnection, String> {
    Optional<SlackWorkspaceConnection> findByUserId(String userId);

    @Transactional
    void deleteByUserId(String userId);
}

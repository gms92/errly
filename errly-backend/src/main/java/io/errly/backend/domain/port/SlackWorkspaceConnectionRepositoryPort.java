package io.errly.backend.domain.port;

import io.errly.backend.domain.SlackWorkspaceConnection;

import java.util.Optional;

public interface SlackWorkspaceConnectionRepositoryPort {
    SlackWorkspaceConnection save(SlackWorkspaceConnection connection);
    Optional<SlackWorkspaceConnection> findByUserId(String userId);
    void deleteByUserId(String userId);
}

package io.errly.backend.infrastructure.persistence;

import io.errly.backend.domain.SlackWorkspaceConnection;
import io.errly.backend.domain.port.SlackWorkspaceConnectionRepositoryPort;
import io.errly.backend.repository.SlackWorkspaceConnectionRepository;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Repository
public class JpaSlackWorkspaceConnectionRepository implements SlackWorkspaceConnectionRepositoryPort {

    private final SlackWorkspaceConnectionRepository springRepo;

    public JpaSlackWorkspaceConnectionRepository(SlackWorkspaceConnectionRepository springRepo) {
        this.springRepo = springRepo;
    }

    @Override
    public SlackWorkspaceConnection save(SlackWorkspaceConnection connection) {
        return springRepo.save(connection);
    }

    @Override
    public Optional<SlackWorkspaceConnection> findByUserId(String userId) {
        return springRepo.findByUserId(userId);
    }

    @Override
    @Transactional
    public void deleteByUserId(String userId) {
        springRepo.deleteByUserId(userId);
    }
}

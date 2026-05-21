package io.errly.backend.infrastructure.persistence;

import io.errly.backend.domain.DiscordConnection;
import io.errly.backend.domain.port.DiscordConnectionRepositoryPort;
import io.errly.backend.repository.DiscordConnectionRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public class JpaDiscordConnectionRepository implements DiscordConnectionRepositoryPort {

    private final DiscordConnectionRepository springRepo;

    public JpaDiscordConnectionRepository(DiscordConnectionRepository springRepo) {
        this.springRepo = springRepo;
    }

    @Override
    public DiscordConnection save(DiscordConnection connection) {
        return springRepo.save(connection);
    }

    @Override
    public Optional<DiscordConnection> findByUserId(String userId) {
        return springRepo.findByUserId(userId);
    }

    @Override
    public void delete(DiscordConnection connection) {
        springRepo.delete(connection);
    }

    @Override
    public void deleteByUserId(String userId) {
        springRepo.deleteByUserId(userId);
    }
}

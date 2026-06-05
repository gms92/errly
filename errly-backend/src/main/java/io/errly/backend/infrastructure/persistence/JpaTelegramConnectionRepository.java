package io.errly.backend.infrastructure.persistence;

import io.errly.backend.domain.TelegramConnection;
import io.errly.backend.domain.port.TelegramConnectionRepositoryPort;
import io.errly.backend.repository.TelegramConnectionRepository;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Repository
public class JpaTelegramConnectionRepository implements TelegramConnectionRepositoryPort {

    private final TelegramConnectionRepository springRepo;

    public JpaTelegramConnectionRepository(TelegramConnectionRepository springRepo) {
        this.springRepo = springRepo;
    }

    @Override
    public TelegramConnection save(TelegramConnection connection) {
        return springRepo.save(connection);
    }

    @Override
    public Optional<TelegramConnection> findByUserId(String userId) {
        return springRepo.findByUserId(userId);
    }

    @Override
    @Transactional
    public void deleteByUserId(String userId) {
        springRepo.deleteByUserId(userId);
    }
}

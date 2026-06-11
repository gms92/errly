package io.errly.backend.infrastructure.persistence;

import io.errly.backend.domain.ProWaitlistEntry;
import io.errly.backend.domain.port.ProWaitlistRepositoryPort;
import io.errly.backend.repository.ProWaitlistRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public class JpaProWaitlistRepository implements ProWaitlistRepositoryPort {

    private final ProWaitlistRepository springRepo;

    public JpaProWaitlistRepository(ProWaitlistRepository springRepo) {
        this.springRepo = springRepo;
    }

    @Override
    public Optional<ProWaitlistEntry> findByUserId(String userId) {
        return springRepo.findByUserId(userId);
    }

    @Override
    public Optional<ProWaitlistEntry> findByEmail(String email) {
        return springRepo.findByEmail(email);
    }

    @Override
    public ProWaitlistEntry save(ProWaitlistEntry entry) {
        return springRepo.save(entry);
    }
}

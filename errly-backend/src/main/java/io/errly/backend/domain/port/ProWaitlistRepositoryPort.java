package io.errly.backend.domain.port;

import io.errly.backend.domain.ProWaitlistEntry;

import java.util.Optional;

public interface ProWaitlistRepositoryPort {
    Optional<ProWaitlistEntry> findByUserId(String userId);
    Optional<ProWaitlistEntry> findByEmail(String email);
    ProWaitlistEntry save(ProWaitlistEntry entry);
}

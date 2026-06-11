package io.errly.backend.repository;

import io.errly.backend.domain.ProWaitlistEntry;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ProWaitlistRepository extends JpaRepository<ProWaitlistEntry, String> {
    Optional<ProWaitlistEntry> findByUserId(String userId);
    Optional<ProWaitlistEntry> findByEmail(String email);
}

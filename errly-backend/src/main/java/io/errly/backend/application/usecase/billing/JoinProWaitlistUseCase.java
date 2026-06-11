package io.errly.backend.application.usecase.billing;

import io.errly.backend.domain.ProWaitlistEntry;
import io.errly.backend.domain.User;
import io.errly.backend.domain.port.ProWaitlistRepositoryPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.util.Locale;

@Component
public class JoinProWaitlistUseCase {

    public record Input(String authenticatedEmail) {}
    public record Output(boolean alreadyJoined) {}

    private final UserRepositoryPort userRepo;
    private final ProWaitlistRepositoryPort waitlistRepo;
    private final Clock clock;

    public JoinProWaitlistUseCase(UserRepositoryPort userRepo, ProWaitlistRepositoryPort waitlistRepo) {
        this(userRepo, waitlistRepo, Clock.systemUTC());
    }

    JoinProWaitlistUseCase(UserRepositoryPort userRepo, ProWaitlistRepositoryPort waitlistRepo, Clock clock) {
        this.userRepo = userRepo;
        this.waitlistRepo = waitlistRepo;
        this.clock = clock;
    }

    public Output execute(Input input) {
        String normalizedEmail = input.authenticatedEmail().trim().toLowerCase(Locale.ROOT);
        User user = userRepo.findByEmail(normalizedEmail).orElseThrow();

        if (waitlistRepo.findByUserId(user.getId()).isPresent() || waitlistRepo.findByEmail(normalizedEmail).isPresent()) {
            return new Output(true);
        }

        ProWaitlistEntry entry = new ProWaitlistEntry();
        entry.setUserId(user.getId());
        entry.setEmail(normalizedEmail);
        entry.setCreatedAt(Instant.now(clock));
        waitlistRepo.save(entry);
        return new Output(false);
    }
}

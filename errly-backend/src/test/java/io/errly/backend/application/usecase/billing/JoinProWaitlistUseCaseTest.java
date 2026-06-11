package io.errly.backend.application.usecase.billing;

import io.errly.backend.domain.ProWaitlistEntry;
import io.errly.backend.domain.port.ProWaitlistRepositoryPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class JoinProWaitlistUseCaseTest {

    @Test
    void savesNormalizedAuthenticatedEmailWhenEntryDoesNotExist() {
        ProWaitlistRepositoryPort waitlistRepo = mock(ProWaitlistRepositoryPort.class);
        UserRepositoryPort userRepo = mock(UserRepositoryPort.class);
        when(userRepo.findByEmail("user@example.com"))
                .thenReturn(Optional.of(CreateStripeCheckoutSessionUseCaseTestHelper.user("user-1", "user@example.com")));
        when(waitlistRepo.findByUserId("user-1")).thenReturn(Optional.empty());
        when(waitlistRepo.findByEmail("user@example.com")).thenReturn(Optional.empty());

        var useCase = new JoinProWaitlistUseCase(
                userRepo,
                waitlistRepo,
                Clock.fixed(Instant.parse("2026-06-10T12:00:00Z"), ZoneOffset.UTC)
        );
        var output = useCase.execute(new JoinProWaitlistUseCase.Input("User@Example.com"));

        assertThat(output.alreadyJoined()).isFalse();
        verify(waitlistRepo).save(argThat(entry ->
                "user-1".equals(entry.getUserId())
                        && "user@example.com".equals(entry.getEmail())
                        && Instant.parse("2026-06-10T12:00:00Z").equals(entry.getCreatedAt())
        ));
    }

    @Test
    void doesNotDuplicateWaitlistEntryWhenUserAlreadyJoined() {
        ProWaitlistRepositoryPort waitlistRepo = mock(ProWaitlistRepositoryPort.class);
        UserRepositoryPort userRepo = mock(UserRepositoryPort.class);
        when(userRepo.findByEmail("user@example.com"))
                .thenReturn(Optional.of(CreateStripeCheckoutSessionUseCaseTestHelper.user("user-1", "user@example.com")));
        when(waitlistRepo.findByUserId("user-1")).thenReturn(Optional.of(existingEntry("user-1", "user@example.com")));

        var useCase = new JoinProWaitlistUseCase(userRepo, waitlistRepo, Clock.systemUTC());
        var output = useCase.execute(new JoinProWaitlistUseCase.Input("user@example.com"));

        assertThat(output.alreadyJoined()).isTrue();
        verify(waitlistRepo, never()).save(any());
    }

    private ProWaitlistEntry existingEntry(String userId, String email) {
        ProWaitlistEntry entry = new ProWaitlistEntry();
        entry.setUserId(userId);
        entry.setEmail(email);
        entry.setCreatedAt(Instant.parse("2026-06-09T12:00:00Z"));
        return entry;
    }
}

package io.errly.backend.application.usecase.auth;

import io.errly.backend.domain.User;
import io.errly.backend.domain.port.PasswordEncoderPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

class ResetPasswordUseCaseTest {

    UserRepositoryPort userRepo;
    PasswordEncoderPort encoder;
    Clock clock;
    ResetPasswordUseCase useCase;

    @BeforeEach
    void setUp() {
        userRepo = mock(UserRepositoryPort.class);
        encoder = mock(PasswordEncoderPort.class);
        clock = Clock.fixed(Instant.parse("2026-05-21T12:00:00Z"), ZoneOffset.UTC);
        useCase = new ResetPasswordUseCase(userRepo, encoder, clock);
        when(encoder.encode("new-secret-123")).thenReturn("hashed-new-secret");
    }

    @Test
    void updatesPasswordAndClearsResetToken() {
        User user = new User();
        user.setPasswordResetToken("reset-token");
        user.setPasswordResetTokenExpiresAt(Instant.parse("2026-05-21T12:30:00Z"));
        when(userRepo.findByPasswordResetToken("reset-token")).thenReturn(Optional.of(user));

        useCase.execute(new ResetPasswordUseCase.Input("reset-token", "new-secret-123"));

        verify(userRepo).save(argThat(savedUser ->
                "hashed-new-secret".equals(savedUser.getPasswordHash()) &&
                savedUser.getPasswordResetToken() == null &&
                savedUser.getPasswordResetTokenExpiresAt() == null
        ));
    }

    @Test
    void rejectsExpiredToken() {
        User user = new User();
        user.setPasswordResetToken("expired-token");
        user.setPasswordResetTokenExpiresAt(Instant.parse("2026-05-21T11:59:59Z"));
        when(userRepo.findByPasswordResetToken("expired-token")).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> useCase.execute(new ResetPasswordUseCase.Input("expired-token", "new-secret-123")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("invalid");
    }

    @Test
    void rejectsShortPassword() {
        when(userRepo.findByPasswordResetToken("token")).thenReturn(Optional.of(new User()));

        assertThatThrownBy(() -> useCase.execute(new ResetPasswordUseCase.Input("token", "short")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("password");
    }
}

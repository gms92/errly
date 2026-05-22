package io.errly.backend.application.usecase.auth;

import io.errly.backend.domain.User;
import io.errly.backend.domain.port.EmailNotificationPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

class RequestPasswordResetUseCaseTest {

    UserRepositoryPort userRepo;
    EmailNotificationPort emailNotificationPort;
    PasswordResetTokenGenerator tokenGenerator;
    Clock clock;
    RequestPasswordResetUseCase useCase;

    @BeforeEach
    void setUp() {
        userRepo = mock(UserRepositoryPort.class);
        emailNotificationPort = mock(EmailNotificationPort.class);
        tokenGenerator = mock(PasswordResetTokenGenerator.class);
        clock = Clock.fixed(Instant.parse("2026-05-21T12:00:00Z"), ZoneOffset.UTC);
        useCase = new RequestPasswordResetUseCase(userRepo, emailNotificationPort, tokenGenerator, clock, "https://errly.dev");
    }

    @Test
    void storesResetTokenAndSendsEmailWhenUserExists() {
        User user = new User();
        user.setEmail("user@example.com");
        when(userRepo.findByEmail("user@example.com")).thenReturn(Optional.of(user));
        when(tokenGenerator.generate()).thenReturn("reset-token");

        useCase.execute(new RequestPasswordResetUseCase.Input("user@example.com"));

        verify(userRepo).save(argThat(savedUser ->
                "reset-token".equals(savedUser.getPasswordResetToken()) &&
                Instant.parse("2026-05-21T13:00:00Z").equals(savedUser.getPasswordResetTokenExpiresAt())
        ));
        verify(emailNotificationPort).sendPasswordResetEmail(
                "user@example.com",
                "https://errly.dev/auth/reset-password?token=reset-token"
        );
    }

    @Test
    void doesNothingWhenUserDoesNotExist() {
        when(userRepo.findByEmail("missing@example.com")).thenReturn(Optional.empty());

        useCase.execute(new RequestPasswordResetUseCase.Input("missing@example.com"));

        verify(userRepo, never()).save(any());
        verify(emailNotificationPort, never()).sendPasswordResetEmail(any(), any());
    }
}

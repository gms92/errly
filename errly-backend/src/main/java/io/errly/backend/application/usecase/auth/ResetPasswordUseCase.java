package io.errly.backend.application.usecase.auth;

import io.errly.backend.domain.User;
import io.errly.backend.domain.port.PasswordEncoderPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;

@Component
public class ResetPasswordUseCase {

    private final UserRepositoryPort userRepository;
    private final PasswordEncoderPort encoder;
    private final Clock clock;

    @Autowired
    public ResetPasswordUseCase(UserRepositoryPort userRepository, PasswordEncoderPort encoder) {
        this(userRepository, encoder, Clock.systemUTC());
    }

    ResetPasswordUseCase(UserRepositoryPort userRepository, PasswordEncoderPort encoder, Clock clock) {
        this.userRepository = userRepository;
        this.encoder = encoder;
        this.clock = clock;
    }

    public record Input(String token, String password) {}

    public void execute(Input input) {
        validatePassword(input.password());

        User user = userRepository.findByPasswordResetToken(input.token())
                .filter(this::tokenStillValid)
                .orElseThrow(() -> new IllegalArgumentException("Reset token is invalid or expired"));

        user.setPasswordHash(encoder.encode(input.password()));
        user.setPasswordResetToken(null);
        user.setPasswordResetTokenExpiresAt(null);
        userRepository.save(user);
    }

    private boolean tokenStillValid(User user) {
        return user.getPasswordResetTokenExpiresAt() != null
                && user.getPasswordResetTokenExpiresAt().isAfter(Instant.now(clock));
    }

    private void validatePassword(String password) {
        if (password == null || password.isBlank() || password.length() < 8) {
            throw new IllegalArgumentException("password must be at least 8 characters");
        }
    }
}

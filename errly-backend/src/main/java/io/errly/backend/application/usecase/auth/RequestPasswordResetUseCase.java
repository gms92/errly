package io.errly.backend.application.usecase.auth;

import io.errly.backend.domain.User;
import io.errly.backend.domain.port.EmailNotificationPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;

@Component
public class RequestPasswordResetUseCase {

    private static final long RESET_TOKEN_TTL_SECONDS = 3600;

    private final UserRepositoryPort userRepository;
    private final EmailNotificationPort emailNotificationPort;
    private final PasswordResetTokenGenerator tokenGenerator;
    private final Clock clock;
    private final String baseUrl;

    @Autowired
    public RequestPasswordResetUseCase(UserRepositoryPort userRepository,
                                       EmailNotificationPort emailNotificationPort,
                                       PasswordResetTokenGenerator tokenGenerator,
                                       @Value("${app.base-url}") String baseUrl) {
        this(userRepository, emailNotificationPort, tokenGenerator, Clock.systemUTC(), baseUrl);
    }

    RequestPasswordResetUseCase(UserRepositoryPort userRepository,
                                EmailNotificationPort emailNotificationPort,
                                PasswordResetTokenGenerator tokenGenerator,
                                Clock clock,
                                String baseUrl) {
        this.userRepository = userRepository;
        this.emailNotificationPort = emailNotificationPort;
        this.tokenGenerator = tokenGenerator;
        this.clock = clock;
        this.baseUrl = baseUrl;
    }

    public record Input(String email) {}

    public void execute(Input input) {
        userRepository.findByEmail(input.email()).ifPresent(this::requestResetFor);
    }

    private void requestResetFor(User user) {
        String token = tokenGenerator.generate();
        Instant expiresAt = Instant.now(clock).plusSeconds(RESET_TOKEN_TTL_SECONDS);
        user.setPasswordResetToken(token);
        user.setPasswordResetTokenExpiresAt(expiresAt);
        userRepository.save(user);
        emailNotificationPort.sendPasswordResetEmail(
                user.getEmail(),
                baseUrl + "/auth/reset-password?token=" + token
        );
    }
}

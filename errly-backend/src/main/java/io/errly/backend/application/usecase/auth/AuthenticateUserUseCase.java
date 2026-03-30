package io.errly.backend.application.usecase.auth;

import io.errly.backend.domain.User;
import io.errly.backend.domain.port.PasswordEncoderPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import org.springframework.stereotype.Component;

@Component
public class AuthenticateUserUseCase {

    private final UserRepositoryPort userRepository;
    private final PasswordEncoderPort encoder;

    public AuthenticateUserUseCase(UserRepositoryPort userRepository, PasswordEncoderPort encoder) {
        this.userRepository = userRepository;
        this.encoder = encoder;
    }

    public record Input(String email, String password) {}
    public record Output(String userId, String email) {}

    public Output execute(Input input) {
        User user = userRepository.findByEmail(input.email())
                .orElseThrow(() -> new IllegalArgumentException("Invalid credentials"));

        if (!encoder.matches(input.password(), user.getPasswordHash())) {
            throw new IllegalArgumentException("Invalid credentials");
        }

        return new Output(user.getId(), user.getEmail());
    }
}

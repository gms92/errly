package io.errly.backend.application.usecase.auth;

import io.errly.backend.domain.User;
import io.errly.backend.domain.port.PasswordEncoderPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class AuthenticateUserUseCaseTest {

    UserRepositoryPort userRepo;
    PasswordEncoderPort encoder;
    AuthenticateUserUseCase useCase;

    @BeforeEach
    void setUp() {
        userRepo = mock(UserRepositoryPort.class);
        encoder = mock(PasswordEncoderPort.class);
        useCase = new AuthenticateUserUseCase(userRepo, encoder);
    }

    @Test
    void authenticatesValidCredentials() {
        User user = new User();
        user.setEmail("a@b.com");
        user.setPasswordHash("hashed");
        when(userRepo.findByEmail("a@b.com")).thenReturn(Optional.of(user));
        when(encoder.matches("secret", "hashed")).thenReturn(true);

        var output = useCase.execute(new AuthenticateUserUseCase.Input("a@b.com", "secret"));

        assertThat(output.email()).isEqualTo("a@b.com");
    }

    @Test
    void rejectsInvalidPassword() {
        User user = new User();
        user.setEmail("a@b.com");
        user.setPasswordHash("hashed");
        when(userRepo.findByEmail("a@b.com")).thenReturn(Optional.of(user));
        when(encoder.matches("wrong", "hashed")).thenReturn(false);

        assertThatThrownBy(() -> useCase.execute(new AuthenticateUserUseCase.Input("a@b.com", "wrong")))
                .isInstanceOf(IllegalArgumentException.class);
    }
}

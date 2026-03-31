package io.errly.backend.application.usecase.auth;

import io.errly.backend.domain.Subscription;
import io.errly.backend.domain.User;
import io.errly.backend.domain.port.PasswordEncoderPort;
import io.errly.backend.domain.port.SubscriptionRepositoryPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

class RegisterUserUseCaseTest {

    UserRepositoryPort userRepo;
    SubscriptionRepositoryPort subscriptionRepo;
    PasswordEncoderPort encoder;
    RegisterUserUseCase useCase;

    @BeforeEach
    void setUp() {
        userRepo = mock(UserRepositoryPort.class);
        subscriptionRepo = mock(SubscriptionRepositoryPort.class);
        encoder = mock(PasswordEncoderPort.class);
        when(encoder.encode(any())).thenReturn("hashed-password");
        useCase = new RegisterUserUseCase(userRepo, subscriptionRepo, encoder);
        when(userRepo.save(any())).thenAnswer(i -> i.getArgument(0));
        when(subscriptionRepo.save(any())).thenAnswer(i -> i.getArgument(0));
    }

    @Test
    void registersNewUser() {
        when(userRepo.findByEmail("a@b.com")).thenReturn(Optional.empty());

        var output = useCase.execute(new RegisterUserUseCase.Input("a@b.com", "secret123"));

        verify(userRepo).save(argThat(u ->
                u.getEmail().equals("a@b.com") &&
                u.getPasswordHash() != null &&
                !u.getPasswordHash().equals("secret123")
        ));
        assertThat(output.email()).isEqualTo("a@b.com");
    }

    @Test
    void rejectsRegisterWhenEmailTaken() {
        when(userRepo.findByEmail("a@b.com")).thenReturn(Optional.of(new User()));

        assertThatThrownBy(() -> useCase.execute(new RegisterUserUseCase.Input("a@b.com", "secret123")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsInvalidEmail() {
        when(userRepo.findByEmail("not-an-email")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> useCase.execute(new RegisterUserUseCase.Input("not-an-email", "validPass1")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("email");
    }

    @Test
    void rejectsEmptyPassword() {
        when(userRepo.findByEmail("a@b.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> useCase.execute(new RegisterUserUseCase.Input("a@b.com", "")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("password");
    }

    @Test
    void rejectsPasswordShorterThan8Chars() {
        when(userRepo.findByEmail("a@b.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> useCase.execute(new RegisterUserUseCase.Input("a@b.com", "abc123")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("password");
    }

    @Test
    void createsFreePlanSubscriptionOnRegister() {
        when(userRepo.findByEmail("a@b.com")).thenReturn(Optional.empty());

        useCase.execute(new RegisterUserUseCase.Input("a@b.com", "secret123"));

        verify(subscriptionRepo).save(argThat(s ->
                s.getPlan().name().equals("FREE") &&
                s.getErrorCountCurrentPeriod() == 0 &&
                s.getCurrentPeriodEnd() != null
        ));
    }
}

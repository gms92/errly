package io.errortracker.backend.service;

import io.errortracker.backend.domain.User;
import io.errortracker.backend.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AuthServiceTest {

    UserRepository userRepo = mock(UserRepository.class);
    BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
    AuthService authService = new AuthService(userRepo, encoder);

    @Test
    void registersNewUser() {
        when(userRepo.findByEmail("test@example.com")).thenReturn(Optional.empty());
        when(userRepo.save(any())).thenAnswer(i -> i.getArgument(0));

        User user = authService.register("test@example.com", "password123");

        assertThat(user.getEmail()).isEqualTo("test@example.com");
        assertThat(encoder.matches("password123", user.getPasswordHash())).isTrue();
    }

    @Test
    void rejectsRegisterWhenEmailTaken() {
        User existing = new User();
        when(userRepo.findByEmail("test@example.com")).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> authService.register("test@example.com", "password"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("Email already registered");
    }

    @Test
    void authenticatesValidCredentials() {
        User user = new User();
        user.setEmail("test@example.com");
        user.setPasswordHash(encoder.encode("password123"));
        when(userRepo.findByEmail("test@example.com")).thenReturn(Optional.of(user));

        User result = authService.authenticate("test@example.com", "password123");
        assertThat(result.getEmail()).isEqualTo("test@example.com");
    }

    @Test
    void rejectsInvalidPassword() {
        User user = new User();
        user.setPasswordHash(encoder.encode("correct"));
        when(userRepo.findByEmail("x@x.com")).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> authService.authenticate("x@x.com", "wrong"))
            .isInstanceOf(IllegalArgumentException.class);
    }
}

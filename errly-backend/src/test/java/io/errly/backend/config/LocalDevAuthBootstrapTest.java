package io.errly.backend.config;

import io.errly.backend.domain.Subscription;
import io.errly.backend.domain.User;
import io.errly.backend.domain.port.PasswordEncoderPort;
import io.errly.backend.domain.port.SubscriptionRepositoryPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class LocalDevAuthBootstrapTest {

    @Test
    void createsUserAndSubscriptionWhenLocalDevAuthIsEnabled() {
        UserRepositoryPort userRepository = mock(UserRepositoryPort.class);
        SubscriptionRepositoryPort subscriptionRepository = mock(SubscriptionRepositoryPort.class);
        PasswordEncoderPort passwordEncoder = mock(PasswordEncoderPort.class);
        LocalDevAuthBootstrap bootstrap = new LocalDevAuthBootstrap(
                new LocalDevAuthProperties(true, "localdev@errly.local", "secret123"),
                userRepository,
                subscriptionRepository,
                passwordEncoder
        );

        when(userRepository.findByEmail("localdev@errly.local")).thenReturn(Optional.empty());
        when(passwordEncoder.encode("secret123")).thenReturn("hashed-secret");
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> {
            User user = invocation.getArgument(0);
            setId(user, "user-1");
            return user;
        });
        when(subscriptionRepository.findByUserId("user-1")).thenReturn(Optional.empty());

        bootstrap.run(new DefaultApplicationArguments(new String[0]));

        verify(userRepository).save(any(User.class));
        verify(subscriptionRepository).save(any(Subscription.class));
    }

    @Test
    void doesNothingWhenUserAndSubscriptionAlreadyExist() {
        UserRepositoryPort userRepository = mock(UserRepositoryPort.class);
        SubscriptionRepositoryPort subscriptionRepository = mock(SubscriptionRepositoryPort.class);
        PasswordEncoderPort passwordEncoder = mock(PasswordEncoderPort.class);
        LocalDevAuthBootstrap bootstrap = new LocalDevAuthBootstrap(
                new LocalDevAuthProperties(true, "localdev@errly.local", "secret123"),
                userRepository,
                subscriptionRepository,
                passwordEncoder
        );
        User user = new User();
        setId(user, "user-1");
        user.setEmail("localdev@errly.local");

        when(userRepository.findByEmail("localdev@errly.local")).thenReturn(Optional.of(user));
        when(subscriptionRepository.findByUserId("user-1")).thenReturn(Optional.of(new Subscription()));

        bootstrap.run(new DefaultApplicationArguments(new String[0]));

        verify(userRepository, never()).save(any(User.class));
        verify(subscriptionRepository, never()).save(any(Subscription.class));
    }

    private static void setId(User user, String id) {
        try {
            var field = User.class.getDeclaredField("id");
            field.setAccessible(true);
            field.set(user, id);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }
}

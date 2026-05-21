package io.errly.backend.config;

import io.errly.backend.domain.Plan;
import io.errly.backend.domain.Subscription;
import io.errly.backend.domain.User;
import io.errly.backend.domain.port.PasswordEncoderPort;
import io.errly.backend.domain.port.SubscriptionRepositoryPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;

import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class LocalDevAuthBootstrapTest {

    @Test
    void createsUserAndSubscriptionWhenLocalDevAuthIsEnabled() {
        UserRepositoryPort userRepository = mock(UserRepositoryPort.class);
        SubscriptionRepositoryPort subscriptionRepository = mock(SubscriptionRepositoryPort.class);
        PasswordEncoderPort passwordEncoder = mock(PasswordEncoderPort.class);
        LocalDevAccountCatalog accountCatalog = new LocalDevAccountCatalog(
                new LocalDevAuthProperties(true, "localdev@errly.local", "secret123")
        );
        LocalDevAuthBootstrap bootstrap = new LocalDevAuthBootstrap(
                new LocalDevAuthProperties(true, "localdev@errly.local", "secret123"),
                accountCatalog,
                userRepository,
                subscriptionRepository,
                passwordEncoder
        );

        when(userRepository.findByEmail("localdev@errly.local")).thenReturn(Optional.empty());
        when(userRepository.findByEmail("localdev-free@errly.local")).thenReturn(Optional.empty());
        when(passwordEncoder.encode("secret123")).thenReturn("hashed-secret");
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> {
            User user = invocation.getArgument(0);
            setId(user, "localdev@errly.local".equals(user.getEmail()) ? "user-pro" : "user-free");
            return user;
        });
        when(subscriptionRepository.findByUserId("user-pro")).thenReturn(Optional.empty());
        when(subscriptionRepository.findByUserId("user-free")).thenReturn(Optional.empty());

        bootstrap.run(new DefaultApplicationArguments(new String[0]));

        verify(userRepository, times(2)).save(any(User.class));
        verify(subscriptionRepository).save(argThat(subscription ->
                subscription.getPlan() == Plan.PRO && "user-pro".equals(subscription.getUserId())
        ));
        verify(subscriptionRepository).save(argThat(subscription ->
                subscription.getPlan() == Plan.FREE && "user-free".equals(subscription.getUserId())
        ));
    }

    @Test
    void updatesExistingSubscriptionsToMatchDevAccountPlans() {
        UserRepositoryPort userRepository = mock(UserRepositoryPort.class);
        SubscriptionRepositoryPort subscriptionRepository = mock(SubscriptionRepositoryPort.class);
        PasswordEncoderPort passwordEncoder = mock(PasswordEncoderPort.class);
        LocalDevAccountCatalog accountCatalog = new LocalDevAccountCatalog(
                new LocalDevAuthProperties(true, "localdev@errly.local", "secret123")
        );
        LocalDevAuthBootstrap bootstrap = new LocalDevAuthBootstrap(
                new LocalDevAuthProperties(true, "localdev@errly.local", "secret123"),
                accountCatalog,
                userRepository,
                subscriptionRepository,
                passwordEncoder
        );
        User proUser = new User();
        setId(proUser, "user-pro");
        proUser.setEmail("localdev@errly.local");
        User freeUser = new User();
        setId(freeUser, "user-free");
        freeUser.setEmail("localdev-free@errly.local");

        Subscription proSubscription = new Subscription();
        proSubscription.setUserId("user-pro");
        proSubscription.setPlan(Plan.FREE);

        Subscription freeSubscription = new Subscription();
        freeSubscription.setUserId("user-free");
        freeSubscription.setPlan(Plan.PRO);

        when(userRepository.findByEmail("localdev@errly.local")).thenReturn(Optional.of(proUser));
        when(userRepository.findByEmail("localdev-free@errly.local")).thenReturn(Optional.of(freeUser));
        when(subscriptionRepository.findByUserId("user-pro")).thenReturn(Optional.of(proSubscription));
        when(subscriptionRepository.findByUserId("user-free")).thenReturn(Optional.of(freeSubscription));

        bootstrap.run(new DefaultApplicationArguments(new String[0]));

        verify(userRepository, never()).save(any(User.class));
        verify(subscriptionRepository).save(argThat(saved ->
                saved == proSubscription && saved.getPlan() == Plan.PRO
        ));
        verify(subscriptionRepository).save(argThat(saved ->
                saved == freeSubscription && saved.getPlan() == Plan.FREE
        ));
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

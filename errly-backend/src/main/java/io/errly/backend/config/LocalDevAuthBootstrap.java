package io.errly.backend.config;

import io.errly.backend.domain.Plan;
import io.errly.backend.domain.Subscription;
import io.errly.backend.domain.SubscriptionStatus;
import io.errly.backend.domain.User;
import io.errly.backend.domain.port.PasswordEncoderPort;
import io.errly.backend.domain.port.SubscriptionRepositoryPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.ZoneOffset;

@Component
@Profile("dev")
@Order(0)
public class LocalDevAuthBootstrap implements ApplicationRunner {

    private final LocalDevAuthProperties properties;
    private final UserRepositoryPort userRepository;
    private final SubscriptionRepositoryPort subscriptionRepository;
    private final PasswordEncoderPort passwordEncoder;

    public LocalDevAuthBootstrap(LocalDevAuthProperties properties,
                                 UserRepositoryPort userRepository,
                                 SubscriptionRepositoryPort subscriptionRepository,
                                 PasswordEncoderPort passwordEncoder) {
        this.properties = properties;
        this.userRepository = userRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!properties.enabled()) {
            return;
        }

        String normalizedEmail = properties.email().trim().toLowerCase();
        User user = userRepository.findByEmail(normalizedEmail)
                .orElseGet(() -> createUser(normalizedEmail));

        if (subscriptionRepository.findByUserId(user.getId()).isEmpty()) {
            subscriptionRepository.save(newSubscription(user.getId()));
        }
    }

    private User createUser(String email) {
        User user = new User();
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(properties.password()));
        return userRepository.save(user);
    }

    private Subscription newSubscription(String userId) {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        int anchorDay = Math.min(today.getDayOfMonth(), 28);

        Subscription subscription = new Subscription();
        subscription.setUserId(userId);
        subscription.setPlan(Plan.FREE);
        subscription.setStatus(SubscriptionStatus.ACTIVE);
        subscription.setBillingAnchorDay(anchorDay);
        subscription.setCurrentPeriodStart(today);
        subscription.setCurrentPeriodEnd(today.plusMonths(1).withDayOfMonth(anchorDay));
        subscription.setErrorCountCurrentPeriod(0L);
        subscription.setEmailAlertCountCurrentPeriod(0L);
        subscription.setAiAnalysisCountCurrentPeriod(0L);
        subscription.setWarningEmailSent(false);
        subscription.setLimitEmailSent(false);
        return subscription;
    }
}

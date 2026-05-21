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
    private final LocalDevAccountCatalog accountCatalog;
    private final UserRepositoryPort userRepository;
    private final SubscriptionRepositoryPort subscriptionRepository;
    private final PasswordEncoderPort passwordEncoder;

    public LocalDevAuthBootstrap(LocalDevAuthProperties properties,
                                 LocalDevAccountCatalog accountCatalog,
                                 UserRepositoryPort userRepository,
                                 SubscriptionRepositoryPort subscriptionRepository,
                                 PasswordEncoderPort passwordEncoder) {
        this.properties = properties;
        this.accountCatalog = accountCatalog;
        this.userRepository = userRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!properties.enabled()) {
            return;
        }

        for (LocalDevAccount account : accountCatalog.accounts()) {
            User user = userRepository.findByEmail(account.email())
                    .orElseGet(() -> createUser(account));

            Subscription subscription = subscriptionRepository.findByUserId(user.getId())
                    .orElseGet(() -> newSubscription(user.getId(), account.plan()));

            subscription.setPlan(account.plan());
            subscriptionRepository.save(subscription);
        }
    }

    private User createUser(LocalDevAccount account) {
        User user = new User();
        user.setEmail(account.email());
        user.setPasswordHash(passwordEncoder.encode(account.password()));
        return userRepository.save(user);
    }

    private Subscription newSubscription(String userId, Plan plan) {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        int anchorDay = Math.min(today.getDayOfMonth(), 28);

        Subscription subscription = new Subscription();
        subscription.setUserId(userId);
        subscription.setPlan(plan);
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

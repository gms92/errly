package io.errly.backend.application.usecase.auth;

import io.errly.backend.domain.*;
import io.errly.backend.domain.port.*;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneOffset;

@Component
public class OAuthLoginUseCase {

    private final UserRepositoryPort userRepository;
    private final OAuthAccountRepositoryPort oAuthAccountRepository;
    private final SubscriptionRepositoryPort subscriptionRepository;

    public OAuthLoginUseCase(UserRepositoryPort userRepository,
                              OAuthAccountRepositoryPort oAuthAccountRepository,
                              SubscriptionRepositoryPort subscriptionRepository) {
        this.userRepository = userRepository;
        this.oAuthAccountRepository = oAuthAccountRepository;
        this.subscriptionRepository = subscriptionRepository;
    }

    public record Input(String email, String provider, String providerId) {}

    @Transactional
    public User execute(Input input) {
        return oAuthAccountRepository
                .findByProviderAndProviderId(input.provider(), input.providerId())
                .map(account -> userRepository.findById(account.getUserId())
                        .orElseThrow(() -> new IllegalStateException(
                                "User not found for OAuth account: " + account.getUserId())))
                .orElseGet(() -> {
                    User user = userRepository.findByEmail(input.email())
                            .orElseGet(() -> createUser(input.email()));

                    OAuthAccount account = new OAuthAccount();
                    account.setUserId(user.getId());
                    account.setProvider(input.provider());
                    account.setProviderId(input.providerId());
                    oAuthAccountRepository.save(account);

                    return user;
                });
    }

    private User createUser(String email) {
        User user = new User();
        user.setEmail(email);
        // passwordHash fica null para usuários OAuth
        User saved = userRepository.save(user);

        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        int anchorDay = Math.min(today.getDayOfMonth(), 28);

        Subscription sub = new Subscription();
        sub.setUserId(saved.getId());
        sub.setPlan(Plan.FREE);
        sub.setStatus(SubscriptionStatus.ACTIVE);
        sub.setBillingAnchorDay(anchorDay);
        sub.setCurrentPeriodStart(today);
        sub.setCurrentPeriodEnd(today.plusMonths(1).withDayOfMonth(anchorDay));
        sub.setErrorCountCurrentPeriod(0L);
        sub.setWarningEmailSent(false);
        sub.setLimitEmailSent(false);
        subscriptionRepository.save(sub);

        return saved;
    }
}

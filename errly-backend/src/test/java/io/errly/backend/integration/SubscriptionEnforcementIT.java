package io.errly.backend.integration;

import io.errly.backend.application.usecase.subscription.EnforceSubscriptionLimitUseCase;
import io.errly.backend.domain.Plan;
import io.errly.backend.domain.Subscription;
import io.errly.backend.domain.SubscriptionStatus;
import io.errly.backend.domain.User;
import io.errly.backend.exception.ErrorLimitExceededException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class SubscriptionEnforcementIT extends IntegrationTestBase {

    @Autowired
    EnforceSubscriptionLimitUseCase enforceSubscriptionLimit;

    private User createUser(String email) {
        User user = new User();
        user.setEmail(email);
        user.setPasswordHash("hash");
        return userRepository.save(user);
    }

    private Subscription createFreeSubscription(String userId, long errorCount) {
        Subscription sub = new Subscription();
        sub.setUserId(userId);
        sub.setPlan(Plan.FREE);
        sub.setStatus(SubscriptionStatus.ACTIVE);
        sub.setBillingAnchorDay(1);
        sub.setCurrentPeriodStart(LocalDate.now().withDayOfMonth(1));
        sub.setCurrentPeriodEnd(LocalDate.now().plusMonths(1).withDayOfMonth(1));
        sub.setErrorCountCurrentPeriod(errorCount);
        sub.setWarningEmailSent(false);
        sub.setLimitEmailSent(false);
        return subscriptionRepository.save(sub);
    }

    @Test
    void counterIncrements() {
        User user = createUser("counter@test.com");
        createFreeSubscription(user.getId(), 0L);

        enforceSubscriptionLimit.execute(new EnforceSubscriptionLimitUseCase.Input(user.getId()));

        Subscription updated = subscriptionRepository.findByUserId(user.getId()).orElseThrow();
        assertThat(updated.getErrorCountCurrentPeriod()).isEqualTo(1L);
    }

    @Test
    void warningFlagPersistedAt80Percent() {
        User user = createUser("warning@test.com");
        // FREE limit = 5000, 80% = 4000. Set to 3999 so after +1 it hits 4000.
        createFreeSubscription(user.getId(), 3999L);

        enforceSubscriptionLimit.execute(new EnforceSubscriptionLimitUseCase.Input(user.getId()));

        Subscription updated = subscriptionRepository.findByUserId(user.getId()).orElseThrow();
        assertThat(updated.isWarningEmailSent()).isTrue();
        assertThat(updated.getErrorCountCurrentPeriod()).isEqualTo(4000L);
    }

    @Test
    void limitBlocksIngestingAndSetsFlag() {
        User user = createUser("limit@test.com");
        // FREE limit = 5000. Set to 4999 so after +1 it hits 5000 (>= limit).
        createFreeSubscription(user.getId(), 4999L);

        assertThatThrownBy(() ->
            enforceSubscriptionLimit.execute(new EnforceSubscriptionLimitUseCase.Input(user.getId()))
        ).isInstanceOf(ErrorLimitExceededException.class);

        Subscription updated = subscriptionRepository.findByUserId(user.getId()).orElseThrow();
        assertThat(updated.isLimitEmailSent()).isTrue();
        assertThat(updated.getErrorCountCurrentPeriod()).isEqualTo(5000L);
    }

    @Test
    void limitEmailNotResentIfAlreadySent() {
        User user = createUser("noresend@test.com");
        Subscription sub = createFreeSubscription(user.getId(), 4999L);
        sub.setLimitEmailSent(true);
        subscriptionRepository.save(sub);

        assertThatThrownBy(() ->
            enforceSubscriptionLimit.execute(new EnforceSubscriptionLimitUseCase.Input(user.getId()))
        ).isInstanceOf(ErrorLimitExceededException.class);

        verify(emailNotificationPort, never()).sendLimitReachedEmail(any(), any());
    }
}

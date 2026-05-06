package io.errly.backend.integration;

import io.errly.backend.application.usecase.subscription.ResetSubscriptionPeriodsUseCase;
import io.errly.backend.domain.Plan;
import io.errly.backend.domain.Subscription;
import io.errly.backend.domain.SubscriptionStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class SubscriptionResetIT extends IntegrationTestBase {

    @Autowired
    ResetSubscriptionPeriodsUseCase resetSubscriptionPeriods;

    private Subscription createExpiredSubscription(LocalDate periodEnd, long errorCount) {
        Subscription sub = new Subscription();
        sub.setUserId("user-reset-" + System.nanoTime());
        sub.setPlan(Plan.FREE);
        sub.setStatus(SubscriptionStatus.ACTIVE);
        sub.setBillingAnchorDay(periodEnd.getDayOfMonth());
        sub.setCurrentPeriodStart(periodEnd.minusMonths(1));
        sub.setCurrentPeriodEnd(periodEnd);
        sub.setErrorCountCurrentPeriod(errorCount);
        sub.setWarningEmailSent(true);
        sub.setLimitEmailSent(true);
        sub.setEmailAlertCountCurrentPeriod(9L);
        sub.setAiAnalysisCountCurrentPeriod(4L);
        return subscriptionRepository.save(sub);
    }

    @Test
    void resetsExpiredPeriod() {
        LocalDate yesterday = LocalDate.now().minusDays(1);
        Subscription sub = createExpiredSubscription(yesterday, 4500L);

        resetSubscriptionPeriods.execute(new ResetSubscriptionPeriodsUseCase.Input(LocalDate.now()));

        Subscription updated = subscriptionRepository.findByUserId(sub.getUserId()).orElseThrow();
        assertThat(updated.getErrorCountCurrentPeriod()).isZero();
        assertThat(updated.isWarningEmailSent()).isFalse();
        assertThat(updated.isLimitEmailSent()).isFalse();
        assertThat(updated.getEmailAlertCountCurrentPeriod()).isZero();
        assertThat(updated.getAiAnalysisCountCurrentPeriod()).isZero();
        assertThat(updated.getCurrentPeriodStart()).isEqualTo(yesterday);
        assertThat(updated.getCurrentPeriodEnd()).isEqualTo(yesterday.plusMonths(1).withDayOfMonth(yesterday.getDayOfMonth()));
    }

    @Test
    void doesNotResetActivePeriod() {
        LocalDate tomorrow = LocalDate.now().plusDays(1);
        Subscription sub = createExpiredSubscription(tomorrow, 1000L);

        resetSubscriptionPeriods.execute(new ResetSubscriptionPeriodsUseCase.Input(LocalDate.now()));

        Subscription unchanged = subscriptionRepository.findByUserId(sub.getUserId()).orElseThrow();
        assertThat(unchanged.getErrorCountCurrentPeriod()).isEqualTo(1000L);
        assertThat(unchanged.isWarningEmailSent()).isTrue();
    }
}

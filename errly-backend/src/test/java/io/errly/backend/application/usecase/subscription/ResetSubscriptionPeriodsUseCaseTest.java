package io.errly.backend.application.usecase.subscription;

import io.errly.backend.domain.Subscription;
import io.errly.backend.domain.port.SubscriptionRepositoryPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ResetSubscriptionPeriodsUseCaseTest {

    private SubscriptionRepositoryPort subscriptionRepo;
    private ResetSubscriptionPeriodsUseCase useCase;

    private static final LocalDate AS_OF = LocalDate.of(2026, 3, 30);

    @BeforeEach
    void setUp() {
        subscriptionRepo = mock(SubscriptionRepositoryPort.class);
        useCase = new ResetSubscriptionPeriodsUseCase(subscriptionRepo);
    }

    private Subscription buildSubscription(LocalDate periodEnd, int anchorDay) {
        Subscription sub = new Subscription();
        sub.setCurrentPeriodStart(periodEnd.minusMonths(1));
        sub.setCurrentPeriodEnd(periodEnd);
        sub.setBillingAnchorDay(anchorDay);
        sub.setErrorCountCurrentPeriod(42L);
        sub.setWarningEmailSent(true);
        sub.setLimitEmailSent(true);
        sub.setEmailAlertCountCurrentPeriod(7L);
        sub.setAiAnalysisCountCurrentPeriod(3L);
        when(subscriptionRepo.save(sub)).thenReturn(sub);
        return sub;
    }

    @Test
    void resetsAllExpiredSubscriptions() {
        Subscription sub1 = buildSubscription(LocalDate.of(2026, 3, 1), 1);
        Subscription sub2 = buildSubscription(LocalDate.of(2026, 3, 15), 15);
        when(subscriptionRepo.findExpiredSubscriptions(AS_OF)).thenReturn(List.of(sub1, sub2));

        useCase.execute(new ResetSubscriptionPeriodsUseCase.Input(AS_OF));

        assertThat(sub1.getErrorCountCurrentPeriod()).isZero();
        assertThat(sub1.isWarningEmailSent()).isFalse();
        assertThat(sub1.isLimitEmailSent()).isFalse();
        assertThat(sub1.getEmailAlertCountCurrentPeriod()).isZero();
        assertThat(sub1.getAiAnalysisCountCurrentPeriod()).isZero();

        assertThat(sub2.getErrorCountCurrentPeriod()).isZero();
        assertThat(sub2.isWarningEmailSent()).isFalse();
        assertThat(sub2.isLimitEmailSent()).isFalse();
        assertThat(sub2.getEmailAlertCountCurrentPeriod()).isZero();
        assertThat(sub2.getAiAnalysisCountCurrentPeriod()).isZero();

        verify(subscriptionRepo, times(2)).save(any(Subscription.class));
    }

    @Test
    void setsNewPeriodDatesCorrectly() {
        LocalDate periodEnd = LocalDate.of(2026, 3, 1);
        int anchorDay = 1;
        Subscription sub = buildSubscription(periodEnd, anchorDay);
        when(subscriptionRepo.findExpiredSubscriptions(AS_OF)).thenReturn(List.of(sub));

        useCase.execute(new ResetSubscriptionPeriodsUseCase.Input(AS_OF));

        assertThat(sub.getCurrentPeriodStart()).isEqualTo(periodEnd);
        assertThat(sub.getCurrentPeriodEnd())
                .isEqualTo(periodEnd.plusMonths(1).withDayOfMonth(anchorDay));
    }

    @Test
    void returnsResetCount() {
        Subscription sub1 = buildSubscription(LocalDate.of(2026, 2, 28), 28);
        Subscription sub2 = buildSubscription(LocalDate.of(2026, 3, 10), 10);
        when(subscriptionRepo.findExpiredSubscriptions(AS_OF)).thenReturn(List.of(sub1, sub2));

        ResetSubscriptionPeriodsUseCase.Output output =
                useCase.execute(new ResetSubscriptionPeriodsUseCase.Input(AS_OF));

        assertThat(output.resetCount()).isEqualTo(2);
    }

    @Test
    void doesNothingWhenNoExpiredSubscriptions() {
        when(subscriptionRepo.findExpiredSubscriptions(AS_OF)).thenReturn(List.of());

        ResetSubscriptionPeriodsUseCase.Output output =
                useCase.execute(new ResetSubscriptionPeriodsUseCase.Input(AS_OF));

        verify(subscriptionRepo, never()).save(any());
        assertThat(output.resetCount()).isZero();
    }
}

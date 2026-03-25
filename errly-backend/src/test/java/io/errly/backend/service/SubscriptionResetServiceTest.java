package io.errly.backend.service;

import io.errly.backend.domain.Plan;
import io.errly.backend.domain.Subscription;
import io.errly.backend.repository.SubscriptionRepository;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.mockito.Mockito.*;

class SubscriptionResetServiceTest {

    SubscriptionRepository subscriptionRepo = mock(SubscriptionRepository.class);
    SubscriptionResetService service = new SubscriptionResetService(subscriptionRepo);

    @Test
    void resetsExpiredSubscription() {
        Subscription sub = new Subscription();
        sub.setUserId("user-1");
        sub.setPlan(Plan.FREE);
        sub.setBillingAnchorDay(15);
        sub.setCurrentPeriodEnd(LocalDate.of(2026, 3, 15));
        sub.setErrorCountCurrentPeriod(4500L);
        sub.setWarningEmailSent(true);
        sub.setLimitEmailSent(false);

        when(subscriptionRepo.findAllByCurrentPeriodEndLessThanEqual(any())).thenReturn(List.of(sub));

        service.resetExpiredPeriods();

        verify(subscriptionRepo).save(argThat(s ->
            s.getErrorCountCurrentPeriod() == 0 &&
            !s.isWarningEmailSent() &&
            !s.isLimitEmailSent() &&
            s.getCurrentPeriodStart().equals(LocalDate.of(2026, 3, 15)) &&
            s.getCurrentPeriodEnd().equals(LocalDate.of(2026, 4, 15))
        ));
    }

    @Test
    void handlesDecemberToJanuaryRollover() {
        Subscription sub = new Subscription();
        sub.setBillingAnchorDay(10);
        sub.setCurrentPeriodEnd(LocalDate.of(2026, 12, 10));
        sub.setErrorCountCurrentPeriod(0L);
        sub.setWarningEmailSent(false);
        sub.setLimitEmailSent(false);

        when(subscriptionRepo.findAllByCurrentPeriodEndLessThanEqual(any())).thenReturn(List.of(sub));

        service.resetExpiredPeriods();

        verify(subscriptionRepo).save(argThat(s ->
            s.getCurrentPeriodEnd().equals(LocalDate.of(2027, 1, 10))
        ));
    }

    @Test
    void doesNotResetSubscriptionNotYetExpired() {
        when(subscriptionRepo.findAllByCurrentPeriodEndLessThanEqual(any())).thenReturn(List.of());

        service.resetExpiredPeriods();

        verify(subscriptionRepo, never()).save(any());
    }
}

package io.errly.backend.service;

import io.errly.backend.domain.Subscription;
import io.errly.backend.repository.SubscriptionRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

@Service
public class SubscriptionResetService {

    private final SubscriptionRepository subscriptionRepo;

    public SubscriptionResetService(SubscriptionRepository subscriptionRepo) {
        this.subscriptionRepo = subscriptionRepo;
    }

    @Scheduled(cron = "0 0 0 * * *", zone = "UTC")
    public void resetExpiredPeriods() {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        List<Subscription> expired = subscriptionRepo.findAllByCurrentPeriodEndLessThanEqual(today);

        for (Subscription sub : expired) {
            LocalDate oldEnd = sub.getCurrentPeriodEnd();
            sub.setCurrentPeriodStart(oldEnd);
            sub.setCurrentPeriodEnd(oldEnd.plusMonths(1).withDayOfMonth(sub.getBillingAnchorDay()));
            sub.setErrorCountCurrentPeriod(0L);
            sub.setWarningEmailSent(false);
            sub.setLimitEmailSent(false);
            subscriptionRepo.save(sub);
        }
    }
}

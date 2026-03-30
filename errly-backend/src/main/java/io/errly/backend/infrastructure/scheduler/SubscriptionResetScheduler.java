package io.errly.backend.infrastructure.scheduler;

import io.errly.backend.application.usecase.subscription.ResetSubscriptionPeriodsUseCase;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.ZoneOffset;

@Component
public class SubscriptionResetScheduler {

    private final ResetSubscriptionPeriodsUseCase useCase;

    public SubscriptionResetScheduler(ResetSubscriptionPeriodsUseCase useCase) {
        this.useCase = useCase;
    }

    @Scheduled(cron = "0 0 0 * * *", zone = "UTC")
    public void resetExpiredPeriods() {
        useCase.execute(new ResetSubscriptionPeriodsUseCase.Input(LocalDate.now(ZoneOffset.UTC)));
    }
}

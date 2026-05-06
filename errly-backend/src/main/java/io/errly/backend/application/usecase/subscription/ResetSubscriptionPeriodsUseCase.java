package io.errly.backend.application.usecase.subscription;

import io.errly.backend.domain.Subscription;
import io.errly.backend.domain.port.SubscriptionRepositoryPort;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;

@Component
public class ResetSubscriptionPeriodsUseCase {

    private final SubscriptionRepositoryPort subscriptionRepo;

    public ResetSubscriptionPeriodsUseCase(SubscriptionRepositoryPort subscriptionRepo) {
        this.subscriptionRepo = subscriptionRepo;
    }

    public record Input(LocalDate asOf) {}
    public record Output(int resetCount) {}

    public Output execute(Input input) {
        List<Subscription> expired = subscriptionRepo.findExpiredSubscriptions(input.asOf());
        int resetCount = 0;
        for (Subscription sub : expired) {
            LocalDate oldEnd = sub.getCurrentPeriodEnd();
            sub.setCurrentPeriodStart(oldEnd);
            sub.setCurrentPeriodEnd(oldEnd.plusMonths(1).withDayOfMonth(sub.getBillingAnchorDay()));
            sub.setErrorCountCurrentPeriod(0L);
            sub.setWarningEmailSent(false);
            sub.setLimitEmailSent(false);
            sub.setEmailAlertCountCurrentPeriod(0L);
            sub.setAiAnalysisCountCurrentPeriod(0L);
            subscriptionRepo.save(sub);
            resetCount++;
        }
        return new Output(resetCount);
    }
}

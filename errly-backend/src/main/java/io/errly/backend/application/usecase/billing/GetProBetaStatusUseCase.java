package io.errly.backend.application.usecase.billing;

import io.errly.backend.domain.port.SubscriptionRepositoryPort;
import org.springframework.stereotype.Component;

@Component
public class GetProBetaStatusUseCase {

    static final int PRO_BETA_CAPACITY = 20;

    public record Output(int capacity, long activeCount, boolean full, long remainingSlots) {}

    private final SubscriptionRepositoryPort subscriptionRepo;

    public GetProBetaStatusUseCase(SubscriptionRepositoryPort subscriptionRepo) {
        this.subscriptionRepo = subscriptionRepo;
    }

    public Output execute() {
        long activeCount = subscriptionRepo.countActiveProSubscriptions();
        long remainingSlots = Math.max(0, PRO_BETA_CAPACITY - activeCount);
        return new Output(PRO_BETA_CAPACITY, activeCount, activeCount >= PRO_BETA_CAPACITY, remainingSlots);
    }
}

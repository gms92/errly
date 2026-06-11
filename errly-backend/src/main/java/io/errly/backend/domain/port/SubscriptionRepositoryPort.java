package io.errly.backend.domain.port;

import io.errly.backend.domain.Subscription;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface SubscriptionRepositoryPort {
    Optional<Subscription> findByUserId(String userId);
    Optional<Subscription> findByExternalSubscriptionId(String externalSubscriptionId);
    Subscription save(Subscription subscription);
    List<Subscription> findExpiredSubscriptions(LocalDate asOf);
    long countActiveProSubscriptions();
    void deleteByUserId(String userId);
}

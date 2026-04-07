package io.errly.backend.domain.port;

import io.errly.backend.domain.Subscription;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface SubscriptionRepositoryPort {
    Optional<Subscription> findByUserId(String userId);
    Subscription save(Subscription subscription);
    List<Subscription> findExpiredSubscriptions(LocalDate asOf);
    void deleteByUserId(String userId);
}

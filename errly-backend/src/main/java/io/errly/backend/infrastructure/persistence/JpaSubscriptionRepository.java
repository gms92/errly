package io.errly.backend.infrastructure.persistence;

import io.errly.backend.domain.Subscription;
import io.errly.backend.domain.port.SubscriptionRepositoryPort;
import io.errly.backend.repository.SubscriptionRepository;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public class JpaSubscriptionRepository implements SubscriptionRepositoryPort {

    private final SubscriptionRepository springRepo;

    public JpaSubscriptionRepository(SubscriptionRepository springRepo) {
        this.springRepo = springRepo;
    }

    @Override
    public Optional<Subscription> findByUserId(String userId) {
        return springRepo.findByUserId(userId);
    }

    @Override
    public Optional<Subscription> findByExternalSubscriptionId(String externalSubscriptionId) {
        return springRepo.findByExternalSubscriptionId(externalSubscriptionId);
    }

    @Override
    public Subscription save(Subscription subscription) {
        return springRepo.save(subscription);
    }

    @Override
    public List<Subscription> findExpiredSubscriptions(LocalDate asOf) {
        return springRepo.findAllByCurrentPeriodEndLessThanEqual(asOf);
    }

    @Override
    public long countActiveProSubscriptions() {
        return springRepo.countActiveProSubscriptions();
    }

    @Override
    @Transactional
    public void deleteByUserId(String userId) {
        springRepo.deleteByUserId(userId);
    }
}

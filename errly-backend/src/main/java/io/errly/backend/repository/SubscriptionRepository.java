package io.errly.backend.repository;

import io.errly.backend.domain.Subscription;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface SubscriptionRepository extends JpaRepository<Subscription, String> {
    Optional<Subscription> findByUserId(String userId);
    Optional<Subscription> findByExternalSubscriptionId(String externalSubscriptionId);
    List<Subscription> findAllByCurrentPeriodEndLessThanEqual(LocalDate date);
    @Query("""
            select count(s)
            from Subscription s
            where s.plan = io.errly.backend.domain.Plan.PRO
              and s.status = io.errly.backend.domain.SubscriptionStatus.ACTIVE
            """)
    long countActiveProSubscriptions();

    @org.springframework.transaction.annotation.Transactional
    void deleteByUserId(String userId);
}

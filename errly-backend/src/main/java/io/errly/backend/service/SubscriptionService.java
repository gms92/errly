package io.errly.backend.service;

import io.errly.backend.domain.Plan;
import io.errly.backend.domain.Subscription;
import io.errly.backend.exception.ErrorLimitExceededException;
import io.errly.backend.repository.SubscriptionRepository;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SubscriptionService {

    private final JdbcTemplate jdbcTemplate;
    private final SubscriptionRepository subscriptionRepo;
    private final EmailService emailService;
    private final TaskExecutor taskExecutor;

    public SubscriptionService(JdbcTemplate jdbcTemplate,
                               SubscriptionRepository subscriptionRepo,
                               EmailService emailService,
                               @Qualifier("errlyTaskExecutor") TaskExecutor taskExecutor) {
        this.jdbcTemplate = jdbcTemplate;
        this.subscriptionRepo = subscriptionRepo;
        this.emailService = emailService;
        this.taskExecutor = taskExecutor;
    }

    @Transactional
    public void incrementAndEnforce(String userId) {
        Long newCount = jdbcTemplate.queryForObject(
            "UPDATE subscriptions " +
            "SET error_count_current_period = error_count_current_period + 1 " +
            "WHERE user_id = ? " +
            "RETURNING error_count_current_period",
            Long.class,
            userId
        );

        Subscription sub = subscriptionRepo.findByUserId(userId)
            .orElseThrow(() -> new IllegalStateException("No subscription for user: " + userId));

        if (sub.getPlan() == Plan.BUSINESS) {
            return; // unlimited — skip all checks
        }

        long limit = PlanLimits.forPlan(sub.getPlan());
        long warningThreshold = PlanLimits.warningThreshold(limit);

        if (newCount >= limit) {
            if (!sub.isLimitEmailSent()) {
                sub.setLimitEmailSent(true);
                subscriptionRepo.save(sub);
                taskExecutor.execute(() -> emailService.sendLimitReachedEmail(sub));
            }
            throw new ErrorLimitExceededException(sub.getPlan(), limit);
        }

        if (newCount >= warningThreshold && !sub.isWarningEmailSent()) {
            sub.setWarningEmailSent(true);
            subscriptionRepo.save(sub);
            taskExecutor.execute(() -> emailService.sendWarningEmail(sub));
        }
    }
}

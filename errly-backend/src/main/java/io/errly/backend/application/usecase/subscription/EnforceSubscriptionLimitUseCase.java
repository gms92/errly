package io.errly.backend.application.usecase.subscription;

import io.errly.backend.domain.Plan;
import io.errly.backend.domain.PlanLimits;
import io.errly.backend.domain.Subscription;
import io.errly.backend.domain.User;
import io.errly.backend.domain.port.EmailNotificationPort;
import io.errly.backend.domain.port.SubscriptionRepositoryPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import io.errly.backend.exception.ErrorLimitExceededException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.task.TaskExecutor;
import org.springframework.stereotype.Component;

@Component
public class EnforceSubscriptionLimitUseCase {

    private static final Logger log = LoggerFactory.getLogger(EnforceSubscriptionLimitUseCase.class);

    private final SubscriptionRepositoryPort subscriptionRepo;
    private final UserRepositoryPort userRepo;
    private final EmailNotificationPort emailService;
    private final TaskExecutor taskExecutor;

    public EnforceSubscriptionLimitUseCase(SubscriptionRepositoryPort subscriptionRepo,
                                           UserRepositoryPort userRepo,
                                           EmailNotificationPort emailService,
                                           TaskExecutor taskExecutor) {
        this.subscriptionRepo = subscriptionRepo;
        this.userRepo = userRepo;
        this.emailService = emailService;
        this.taskExecutor = taskExecutor;
    }

    public record Input(String userId) {}
    public record Output() {}

    public Output execute(Input input) {
        Subscription sub = subscriptionRepo.findByUserId(input.userId())
                .orElseThrow(() -> new IllegalStateException("No subscription found for user: " + input.userId()));

        sub.setErrorCountCurrentPeriod(sub.getErrorCountCurrentPeriod() + 1);
        sub = subscriptionRepo.save(sub);

        Plan plan = sub.getPlan();
        long count = sub.getErrorCountCurrentPeriod();
        log.debug("SUBSCRIPTION enforce: userId={} plan={} count={}", input.userId(), plan, count);

        if (plan == Plan.BUSINESS) {
            return new Output();
        }

        long limit = PlanLimits.forPlan(plan);
        long warningThreshold = PlanLimits.warningThreshold(limit);

        if (count >= limit) {
            log.debug("SUBSCRIPTION limit reached: userId={} count={} limit={}", input.userId(), count, limit);
            if (!sub.isLimitEmailSent()) {
                sub.setLimitEmailSent(true);
                final Subscription savedSub = subscriptionRepo.save(sub);
                final String userEmail = userRepo.findById(input.userId())
                        .map(User::getEmail)
                        .orElseThrow(() -> new IllegalStateException("No user found for id: " + input.userId()));
                taskExecutor.execute(() -> emailService.sendLimitReachedEmail(userEmail, savedSub));
            }
            throw new ErrorLimitExceededException(plan, limit);
        }

        if (count >= warningThreshold && !sub.isWarningEmailSent()) {
            sub.setWarningEmailSent(true);
            final Subscription savedSub = subscriptionRepo.save(sub);
            final String userEmail = userRepo.findById(input.userId())
                    .map(User::getEmail)
                    .orElseThrow(() -> new IllegalStateException("No user found for id: " + input.userId()));
            taskExecutor.execute(() -> emailService.sendWarningEmail(userEmail, savedSub));
        }

        return new Output();
    }
}

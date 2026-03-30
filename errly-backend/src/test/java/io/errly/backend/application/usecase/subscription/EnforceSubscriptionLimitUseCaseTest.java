package io.errly.backend.application.usecase.subscription;

import io.errly.backend.domain.Plan;
import io.errly.backend.domain.PlanLimits;
import io.errly.backend.domain.Subscription;
import io.errly.backend.domain.User;
import io.errly.backend.domain.port.EmailNotificationPort;
import io.errly.backend.domain.port.SubscriptionRepositoryPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import io.errly.backend.exception.ErrorLimitExceededException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.task.TaskExecutor;

import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class EnforceSubscriptionLimitUseCaseTest {

    private SubscriptionRepositoryPort subscriptionRepo;
    private UserRepositoryPort userRepo;
    private EmailNotificationPort emailService;
    private TaskExecutor taskExecutor;
    private EnforceSubscriptionLimitUseCase useCase;

    private static final String USER_ID = "user-123";
    private static final String USER_EMAIL = "user@example.com";

    @BeforeEach
    void setUp() {
        subscriptionRepo = mock(SubscriptionRepositoryPort.class);
        userRepo = mock(UserRepositoryPort.class);
        emailService = mock(EmailNotificationPort.class);
        taskExecutor = mock(TaskExecutor.class);
        useCase = new EnforceSubscriptionLimitUseCase(subscriptionRepo, userRepo, emailService, taskExecutor);

        User user = new User();
        user.setEmail(USER_EMAIL);
        when(userRepo.findById(USER_ID)).thenReturn(Optional.of(user));
    }

    private Subscription buildSubscription(Plan plan, long count, boolean warningEmailSent, boolean limitEmailSent) {
        Subscription sub = new Subscription();
        sub.setPlan(plan);
        sub.setErrorCountCurrentPeriod(count);
        sub.setWarningEmailSent(warningEmailSent);
        sub.setLimitEmailSent(limitEmailSent);
        return sub;
    }

    @Test
    void incrementsCount() {
        Subscription sub = buildSubscription(Plan.FREE, 0L, false, false);
        when(subscriptionRepo.findByUserId(USER_ID)).thenReturn(Optional.of(sub));
        when(subscriptionRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));

        useCase.execute(new EnforceSubscriptionLimitUseCase.Input(USER_ID));

        verify(subscriptionRepo).save(argThat(s -> s.getErrorCountCurrentPeriod() == 1L));
    }

    @Test
    void businessPlanSkipsAllChecks() {
        Subscription sub = buildSubscription(Plan.BUSINESS, 999_999L, false, false);
        when(subscriptionRepo.findByUserId(USER_ID)).thenReturn(Optional.of(sub));
        when(subscriptionRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));

        assertThatCode(() -> useCase.execute(new EnforceSubscriptionLimitUseCase.Input(USER_ID)))
                .doesNotThrowAnyException();

        verify(taskExecutor, never()).execute(any());
    }

    @Test
    void throwsWhenLimitExceeded() {
        long limit = PlanLimits.FREE_LIMIT;
        Subscription sub = buildSubscription(Plan.FREE, limit, false, false);
        when(subscriptionRepo.findByUserId(USER_ID)).thenReturn(Optional.of(sub));
        when(subscriptionRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));

        assertThatThrownBy(() -> useCase.execute(new EnforceSubscriptionLimitUseCase.Input(USER_ID)))
                .isInstanceOf(ErrorLimitExceededException.class);
    }

    @Test
    void sendsLimitEmailOnce() {
        long limit = PlanLimits.FREE_LIMIT;
        Subscription sub = buildSubscription(Plan.FREE, limit, false, false);
        when(subscriptionRepo.findByUserId(USER_ID)).thenReturn(Optional.of(sub));
        when(subscriptionRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));

        doAnswer(inv -> {
            inv.getArgument(0, Runnable.class).run();
            return null;
        }).when(taskExecutor).execute(any());

        assertThatThrownBy(() -> useCase.execute(new EnforceSubscriptionLimitUseCase.Input(USER_ID)))
                .isInstanceOf(ErrorLimitExceededException.class);

        verify(emailService).sendLimitReachedEmail(eq(USER_EMAIL), any(Subscription.class));
    }

    @Test
    void doesNotSendLimitEmailTwice() {
        long limit = PlanLimits.FREE_LIMIT;
        Subscription sub = buildSubscription(Plan.FREE, limit, false, true);
        when(subscriptionRepo.findByUserId(USER_ID)).thenReturn(Optional.of(sub));
        when(subscriptionRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));

        assertThatThrownBy(() -> useCase.execute(new EnforceSubscriptionLimitUseCase.Input(USER_ID)))
                .isInstanceOf(ErrorLimitExceededException.class);

        verify(taskExecutor, never()).execute(any());
        verify(emailService, never()).sendLimitReachedEmail(any(), any());
    }

    @Test
    void sendsWarningEmailAtThreshold() {
        long limit = PlanLimits.FREE_LIMIT;
        long warningThreshold = PlanLimits.warningThreshold(limit);
        Subscription sub = buildSubscription(Plan.FREE, warningThreshold, false, false);
        when(subscriptionRepo.findByUserId(USER_ID)).thenReturn(Optional.of(sub));
        when(subscriptionRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));

        doAnswer(inv -> {
            inv.getArgument(0, Runnable.class).run();
            return null;
        }).when(taskExecutor).execute(any());

        useCase.execute(new EnforceSubscriptionLimitUseCase.Input(USER_ID));

        verify(emailService).sendWarningEmail(eq(USER_EMAIL), any(Subscription.class));
    }

    @Test
    void doesNotSendWarningEmailTwice() {
        long limit = PlanLimits.FREE_LIMIT;
        long warningThreshold = PlanLimits.warningThreshold(limit);
        Subscription sub = buildSubscription(Plan.FREE, warningThreshold, true, false);
        when(subscriptionRepo.findByUserId(USER_ID)).thenReturn(Optional.of(sub));
        when(subscriptionRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));

        useCase.execute(new EnforceSubscriptionLimitUseCase.Input(USER_ID));

        verify(taskExecutor, never()).execute(any());
        verify(emailService, never()).sendWarningEmail(any(), any());
    }
}

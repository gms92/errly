package io.errly.backend.service;

import io.errly.backend.domain.Plan;
import io.errly.backend.domain.Subscription;
import io.errly.backend.domain.SubscriptionStatus;
import io.errly.backend.domain.User;
import io.errly.backend.exception.ErrorLimitExceededException;
import io.errly.backend.repository.SubscriptionRepository;
import io.errly.backend.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.task.SyncTaskExecutor;
import org.springframework.core.task.TaskExecutor;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class SubscriptionServiceTest {

    JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
    SubscriptionRepository subscriptionRepo = mock(SubscriptionRepository.class);
    EmailService emailService = mock(EmailService.class);
    TaskExecutor taskExecutor = new SyncTaskExecutor(); // runs inline in tests
    UserRepository userRepo = mock(UserRepository.class);
    SubscriptionService service = new SubscriptionService(jdbcTemplate, subscriptionRepo, emailService, taskExecutor, userRepo);

    Subscription freeSub;

    @BeforeEach
    void setUp() {
        freeSub = new Subscription();
        freeSub.setUserId("user-1");
        freeSub.setPlan(Plan.FREE);
        freeSub.setStatus(SubscriptionStatus.ACTIVE);
        freeSub.setErrorCountCurrentPeriod(0L);
        freeSub.setWarningEmailSent(false);
        freeSub.setLimitEmailSent(false);
        freeSub.setCurrentPeriodEnd(LocalDate.now().plusMonths(1));

        User testUser = new User();
        testUser.setEmail("user@example.com");
        when(userRepo.findById(any())).thenReturn(Optional.of(testUser));
    }

    @Test
    void acceptsErrorWhenBelowLimit() {
        when(jdbcTemplate.queryForObject(anyString(), eq(Long.class), eq("user-1"))).thenReturn(100L);
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(freeSub));

        assertThatCode(() -> service.incrementAndEnforce("user-1")).doesNotThrowAnyException();
    }

    @Test
    void throws429WhenLimitReached() {
        when(jdbcTemplate.queryForObject(anyString(), eq(Long.class), eq("user-1"))).thenReturn(5001L);
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(freeSub));

        assertThatThrownBy(() -> service.incrementAndEnforce("user-1"))
            .isInstanceOf(ErrorLimitExceededException.class);
    }

    @Test
    void sendsLimitEmailOnceWhenLimitReached() {
        when(jdbcTemplate.queryForObject(anyString(), eq(Long.class), eq("user-1"))).thenReturn(5000L);
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(freeSub));

        assertThatThrownBy(() -> service.incrementAndEnforce("user-1"))
            .isInstanceOf(ErrorLimitExceededException.class);

        verify(emailService).sendLimitReachedEmail(anyString(), eq(freeSub));
        verify(subscriptionRepo).save(argThat(s -> s.isLimitEmailSent()));
    }

    @Test
    void doesNotSendLimitEmailIfAlreadySent() {
        freeSub.setLimitEmailSent(true);
        when(jdbcTemplate.queryForObject(anyString(), eq(Long.class), eq("user-1"))).thenReturn(5001L);
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(freeSub));

        assertThatThrownBy(() -> service.incrementAndEnforce("user-1"))
            .isInstanceOf(ErrorLimitExceededException.class);

        verify(emailService, never()).sendLimitReachedEmail(any(), any());
    }

    @Test
    void sendsWarningEmailOnceAt80Percent() {
        when(jdbcTemplate.queryForObject(anyString(), eq(Long.class), eq("user-1"))).thenReturn(4000L);
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(freeSub));

        service.incrementAndEnforce("user-1");

        verify(emailService).sendWarningEmail(anyString(), eq(freeSub));
        verify(subscriptionRepo).save(argThat(s -> s.isWarningEmailSent()));
    }

    @Test
    void doesNotSendWarningEmailIfAlreadySent() {
        freeSub.setWarningEmailSent(true);
        when(jdbcTemplate.queryForObject(anyString(), eq(Long.class), eq("user-1"))).thenReturn(4000L);
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(freeSub));

        service.incrementAndEnforce("user-1");

        verify(emailService, never()).sendWarningEmail(any(), any());
    }

    @Test
    void businessPlanNeverThrows() {
        Subscription bizSub = new Subscription();
        bizSub.setUserId("user-2");
        bizSub.setPlan(Plan.BUSINESS);
        bizSub.setStatus(SubscriptionStatus.ACTIVE);
        bizSub.setWarningEmailSent(false);
        bizSub.setLimitEmailSent(false);

        when(jdbcTemplate.queryForObject(anyString(), eq(Long.class), eq("user-2"))).thenReturn(Long.MAX_VALUE);
        when(subscriptionRepo.findByUserId("user-2")).thenReturn(Optional.of(bizSub));

        assertThatCode(() -> service.incrementAndEnforce("user-2")).doesNotThrowAnyException();
        verify(emailService, never()).sendWarningEmail(any(), any());
        verify(emailService, never()).sendLimitReachedEmail(any(), any());
    }
}

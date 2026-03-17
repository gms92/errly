package io.errortracker.backend.service;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class AlertRateLimiterTest {

    AlertRateLimiter limiter = new AlertRateLimiter();

    @Test
    void allowsFirstEmail() {
        assertThat(limiter.tryAcquire("proj-1")).isTrue();
    }

    @Test
    void allowsUpToTenEmailsPerProject() {
        for (int i = 0; i < 10; i++) {
            assertThat(limiter.tryAcquire("proj-2")).isTrue();
        }
        assertThat(limiter.tryAcquire("proj-2")).isFalse();
    }

    @Test
    void differentProjectsHaveIndependentLimits() {
        for (int i = 0; i < 10; i++) {
            limiter.tryAcquire("proj-3");
        }
        assertThat(limiter.tryAcquire("proj-4")).isTrue();
    }
}

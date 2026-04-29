package io.errly.backend.application.usecase.trackedmethod;

import io.errly.backend.boundaries.IngestTrackedMethodRequest;
import io.errly.backend.application.usecase.alert.SendTrackedMethodAlertUseCase;
import io.errly.backend.domain.Plan;
import io.errly.backend.domain.TrackedMethodDocument;
import io.errly.backend.domain.TrackedMethodTrend;
import io.errly.backend.domain.port.TrackedMethodRepositoryPort;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class IngestTrackedMethodUseCaseTest {

    @Test
    void createsAggregateOnFirstExecution() {
        TrackedMethodRepositoryPort repo = mock(TrackedMethodRepositoryPort.class);
        SendTrackedMethodAlertUseCase sendTrackedMethodAlert = mock(SendTrackedMethodAlertUseCase.class);
        when(repo.findByProjectIdAndClassNameAndMethodName("project-1", "io.errly.demo.CheckoutService", "calculateTotal"))
                .thenReturn(Optional.empty());
        when(repo.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(sendTrackedMethodAlert.execute(any())).thenReturn(new SendTrackedMethodAlertUseCase.Output());

        IngestTrackedMethodUseCase useCase = new IngestTrackedMethodUseCase(repo, sendTrackedMethodAlert);
        Instant timestamp = Instant.parse("2026-04-11T12:00:00Z");

        TrackedMethodDocument document = useCase.execute(new IngestTrackedMethodUseCase.Input(
                "project-1",
                "user-1",
                Plan.PRO,
                new IngestTrackedMethodRequest("checkout", "io.errly.demo.CheckoutService", "calculateTotal", 42L, "success", timestamp)
        )).document();

        assertEquals("project-1", document.getProjectId());
        assertEquals("checkout", document.getGroup());
        assertEquals("io.errly.demo.CheckoutService", document.getClassName());
        assertEquals("calculateTotal", document.getMethodName());
        assertEquals(1L, document.getExecutionCount());
        assertEquals(0L, document.getErrorCount());
        assertEquals(42L, document.getTotalDurationMs());
        assertEquals(42L, document.getMinDurationMs());
        assertEquals(42L, document.getMaxDurationMs());
        assertEquals(timestamp, document.getFirstSeenAt());
        assertEquals(timestamp, document.getLastSeenAt());
        assertNotNull(document.getTrend());
        assertEquals(1L, document.getTrend().getCurrentWindowExecutions());
        assertEquals(0L, document.getTrend().getCurrentWindowErrors());

        verify(repo).save(document);
        verify(sendTrackedMethodAlert, never()).execute(any());
    }

    @Test
    void incrementsExecutionAndErrorCountsOnLaterExecution() {
        TrackedMethodRepositoryPort repo = mock(TrackedMethodRepositoryPort.class);
        SendTrackedMethodAlertUseCase sendTrackedMethodAlert = mock(SendTrackedMethodAlertUseCase.class);
        TrackedMethodDocument existing = new TrackedMethodDocument();
        existing.setId("tm-1");
        existing.setProjectId("project-1");
        existing.setGroup("checkout");
        existing.setClassName("io.errly.demo.CheckoutService");
        existing.setMethodName("calculateTotal");
        existing.setExecutionCount(3L);
        existing.setErrorCount(1L);
        existing.setTotalDurationMs(120L);
        existing.setMinDurationMs(30L);
        existing.setMaxDurationMs(50L);
        existing.setFirstSeenAt(Instant.parse("2026-04-10T12:00:00Z"));
        existing.setLastSeenAt(Instant.parse("2026-04-10T13:00:00Z"));
        TrackedMethodTrend trend = new TrackedMethodTrend();
        trend.setWindowStart(Instant.parse("2026-04-11T10:00:00Z"));
        trend.setCurrentWindowExecutions(1L);
        trend.setCurrentWindowErrors(0L);
        existing.setTrend(trend);

        when(repo.findByProjectIdAndClassNameAndMethodName("project-1", "io.errly.demo.CheckoutService", "calculateTotal"))
                .thenReturn(Optional.of(existing));
        when(repo.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(sendTrackedMethodAlert.execute(any())).thenReturn(new SendTrackedMethodAlertUseCase.Output());

        IngestTrackedMethodUseCase useCase = new IngestTrackedMethodUseCase(repo, sendTrackedMethodAlert);
        Instant timestamp = Instant.parse("2026-04-11T12:00:00Z");

        TrackedMethodDocument document = useCase.execute(new IngestTrackedMethodUseCase.Input(
                "project-1",
                "user-1",
                Plan.PRO,
                new IngestTrackedMethodRequest("checkout", "io.errly.demo.CheckoutService", "calculateTotal", 90L, "error", timestamp)
        )).document();

        assertEquals(4L, document.getExecutionCount());
        assertEquals(2L, document.getErrorCount());
        assertEquals(210L, document.getTotalDurationMs());
        assertEquals(30L, document.getMinDurationMs());
        assertEquals(90L, document.getMaxDurationMs());
        assertEquals(timestamp, document.getLastSeenAt());
        assertEquals(2L, document.getTrend().getCurrentWindowExecutions());
        assertEquals(1L, document.getTrend().getCurrentWindowErrors());
        assertEquals(1, document.getRecentErrors().size());

        verify(repo).save(document);
        verify(sendTrackedMethodAlert).execute(any(SendTrackedMethodAlertUseCase.Input.class));
    }

    @Test
    void updatesBasicTrendCountersForRepeatedSuccesses() {
        TrackedMethodRepositoryPort repo = mock(TrackedMethodRepositoryPort.class);
        SendTrackedMethodAlertUseCase sendTrackedMethodAlert = mock(SendTrackedMethodAlertUseCase.class);
        TrackedMethodDocument existing = new TrackedMethodDocument();
        existing.setProjectId("project-1");
        existing.setClassName("io.errly.demo.CheckoutService");
        existing.setMethodName("calculateTotal");
        existing.setExecutionCount(1L);
        existing.setErrorCount(0L);
        TrackedMethodTrend trend = new TrackedMethodTrend();
        trend.setWindowStart(Instant.parse("2026-04-11T11:00:00Z"));
        trend.setCurrentWindowExecutions(1L);
        trend.setCurrentWindowErrors(0L);
        existing.setTrend(trend);

        when(repo.findByProjectIdAndClassNameAndMethodName("project-1", "io.errly.demo.CheckoutService", "calculateTotal"))
                .thenReturn(Optional.of(existing));
        when(repo.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(sendTrackedMethodAlert.execute(any())).thenReturn(new SendTrackedMethodAlertUseCase.Output());

        IngestTrackedMethodUseCase useCase = new IngestTrackedMethodUseCase(repo, sendTrackedMethodAlert);

        TrackedMethodDocument document = useCase.execute(new IngestTrackedMethodUseCase.Input(
                "project-1",
                "user-1",
                Plan.PRO,
                new IngestTrackedMethodRequest(null, "io.errly.demo.CheckoutService", "calculateTotal", 10L, "success", Instant.parse("2026-04-11T12:00:00Z"))
        )).document();

        assertEquals(2L, document.getTrend().getCurrentWindowExecutions());
        assertEquals(0L, document.getTrend().getCurrentWindowErrors());
    }

    @Test
    void preservesZeroAsRealMinimumDuration() {
        TrackedMethodRepositoryPort repo = mock(TrackedMethodRepositoryPort.class);
        SendTrackedMethodAlertUseCase sendTrackedMethodAlert = mock(SendTrackedMethodAlertUseCase.class);
        TrackedMethodDocument existing = new TrackedMethodDocument();
        existing.setProjectId("project-1");
        existing.setClassName("io.errly.demo.CheckoutService");
        existing.setMethodName("calculateTotal");
        existing.setExecutionCount(1L);
        existing.setTotalDurationMs(0L);
        existing.setMinDurationMs(0L);
        existing.setMaxDurationMs(0L);
        existing.setFirstSeenAt(Instant.parse("2026-04-11T11:00:00Z"));
        existing.setLastSeenAt(Instant.parse("2026-04-11T11:00:00Z"));

        when(repo.findByProjectIdAndClassNameAndMethodName("project-1", "io.errly.demo.CheckoutService", "calculateTotal"))
                .thenReturn(Optional.of(existing));
        when(repo.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(sendTrackedMethodAlert.execute(any())).thenReturn(new SendTrackedMethodAlertUseCase.Output());

        IngestTrackedMethodUseCase useCase = new IngestTrackedMethodUseCase(repo, sendTrackedMethodAlert);

        TrackedMethodDocument document = useCase.execute(new IngestTrackedMethodUseCase.Input(
                "project-1",
                "user-1",
                Plan.PRO,
                new IngestTrackedMethodRequest(null, "io.errly.demo.CheckoutService", "calculateTotal", 10L, "success", Instant.parse("2026-04-11T12:00:00Z"))
        )).document();

        assertEquals(0L, document.getMinDurationMs());
        assertEquals(10L, document.getMaxDurationMs());
    }

    @Test
    void rejectsUnsupportedStatusAtUseCaseLevel() {
        TrackedMethodRepositoryPort repo = mock(TrackedMethodRepositoryPort.class);
        SendTrackedMethodAlertUseCase sendTrackedMethodAlert = mock(SendTrackedMethodAlertUseCase.class);
        IngestTrackedMethodUseCase useCase = new IngestTrackedMethodUseCase(repo, sendTrackedMethodAlert);

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () ->
                useCase.execute(new IngestTrackedMethodUseCase.Input(
                        "project-1",
                        "user-1",
                        Plan.PRO,
                        new IngestTrackedMethodRequest(
                                "checkout",
                                "io.errly.demo.CheckoutService",
                                "calculateTotal",
                                5L,
                                "warning",
                                Instant.parse("2026-04-11T12:00:00Z")
                        )
                ))
        );

        assertEquals("Unsupported tracked method status: warning", ex.getMessage());
    }
}

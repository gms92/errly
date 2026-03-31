package io.errly.backend.application.usecase.ingestion;

import io.errly.backend.application.usecase.alert.SendNewErrorAlertUseCase;
import io.errly.backend.application.usecase.alert.SendSpikeAlertUseCase;
import io.errly.backend.application.usecase.subscription.EnforceSubscriptionLimitUseCase;
import io.errly.backend.boundaries.IngestErrorRequest;
import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.Plan;
import io.errly.backend.domain.port.ErrorDocumentBodyPort;
import io.errly.backend.domain.port.ErrorDocumentRepositoryPort;
import io.errly.backend.domain.port.LlmServicePort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.task.TaskExecutor;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class IngestErrorUseCaseTest {

    ErrorDocumentRepositoryPort errorRepo;
    LlmServicePort llmService;
    ErrorDocumentBodyPort bodyPort;
    EnforceSubscriptionLimitUseCase enforceUseCase;
    SendNewErrorAlertUseCase sendNewErrorAlert;
    SendSpikeAlertUseCase sendSpikeAlert;
    TaskExecutor taskExecutor;
    IngestErrorUseCase useCase;

    @BeforeEach
    void setUp() {
        errorRepo = mock(ErrorDocumentRepositoryPort.class);
        llmService = mock(LlmServicePort.class);
        bodyPort = mock(ErrorDocumentBodyPort.class);
        enforceUseCase = mock(EnforceSubscriptionLimitUseCase.class);
        sendNewErrorAlert = mock(SendNewErrorAlertUseCase.class);
        sendSpikeAlert = mock(SendSpikeAlertUseCase.class);
        taskExecutor = mock(TaskExecutor.class);

        when(enforceUseCase.execute(any())).thenReturn(new EnforceSubscriptionLimitUseCase.Output());
        when(sendNewErrorAlert.execute(any())).thenReturn(new SendNewErrorAlertUseCase.Output());
        when(sendSpikeAlert.execute(any())).thenReturn(new SendSpikeAlertUseCase.Output());
        when(errorRepo.save(any())).thenAnswer(i -> i.getArgument(0));
        when(llmService.analyze(any())).thenReturn("analysis result");

        useCase = new IngestErrorUseCase(errorRepo, llmService, bodyPort, enforceUseCase,
                sendNewErrorAlert, sendSpikeAlert, taskExecutor);
    }

    private IngestErrorRequest basicPayload() {
        return new IngestErrorRequest(
                "java.lang.NullPointerException",
                "null",
                "at Foo.bar(Foo.java:10)",
                "Foo",
                "bar",
                10,
                null,
                null
        );
    }

    @Test
    void createsNewErrorDocument() {
        when(errorRepo.findByProjectIdAndTopClassAndTopMethodAndTopLine(any(), any(), any(), anyInt()))
                .thenReturn(Optional.empty());

        IngestErrorUseCase.Output output = useCase.execute(
                new IngestErrorUseCase.Input("proj1", "user1", Plan.PRO, basicPayload()));

        ErrorDocument doc = output.document();
        assertThat(doc.getProjectId()).isEqualTo("proj1");
        assertThat(doc.getExceptionClass()).isEqualTo("java.lang.NullPointerException");
        assertThat(doc.getTopClass()).isEqualTo("Foo");
        assertThat(doc.getTopMethod()).isEqualTo("bar");
        assertThat(doc.getTopLine()).isEqualTo(10);
        assertThat(doc.getAnalysis()).isEqualTo("analysis result");
        verify(llmService).analyze(any());
        verify(errorRepo, times(2)).save(any());
    }

    @Test
    void incrementsExistingErrorDocument() {
        ErrorDocument existing = new ErrorDocument();
        existing.setProjectId("proj1");
        existing.setTopClass("Foo");
        existing.setTopMethod("bar");
        existing.setTopLine(10);
        existing.setCount(3);
        existing.setRecentHits(2);
        existing.setRecentWindowStart(Instant.now());
        existing.setLastSeenAt(Instant.now().minusSeconds(60));

        when(errorRepo.findByProjectIdAndTopClassAndTopMethodAndTopLine("proj1", "Foo", "bar", 10))
                .thenReturn(Optional.of(existing));

        IngestErrorUseCase.Output output = useCase.execute(
                new IngestErrorUseCase.Input("proj1", "user1", Plan.PRO, basicPayload()));

        ErrorDocument doc = output.document();
        assertThat(doc.getCount()).isEqualTo(4L);
        assertThat(doc.getLastSeenAt()).isNotNull();
        verify(errorRepo).save(existing);
    }

    @Test
    void callsEnforceSubscriptionLimit() {
        when(errorRepo.findByProjectIdAndTopClassAndTopMethodAndTopLine(any(), any(), any(), anyInt()))
                .thenReturn(Optional.empty());

        useCase.execute(new IngestErrorUseCase.Input("proj1", "user42", Plan.FREE, basicPayload()));

        verify(enforceUseCase).execute(new EnforceSubscriptionLimitUseCase.Input("user42"));
    }

    @Test
    void sendsNewErrorAlertForNonFreePlan() {
        when(errorRepo.findByProjectIdAndTopClassAndTopMethodAndTopLine(any(), any(), any(), anyInt()))
                .thenReturn(Optional.empty());

        useCase.execute(new IngestErrorUseCase.Input("proj1", "user1", Plan.PRO, basicPayload()));

        verify(sendNewErrorAlert).execute(any(SendNewErrorAlertUseCase.Input.class));
    }

    @Test
    void doesNotSendNewErrorAlertForFreePlan() {
        when(errorRepo.findByProjectIdAndTopClassAndTopMethodAndTopLine(any(), any(), any(), anyInt()))
                .thenReturn(Optional.empty());

        useCase.execute(new IngestErrorUseCase.Input("proj1", "user1", Plan.FREE, basicPayload()));

        verify(sendNewErrorAlert, never()).execute(any());
    }

    @Test
    void sendsSpikeAlertWhenRecentHitsThresholdMet() {
        ErrorDocument existing = new ErrorDocument();
        existing.setProjectId("proj1");
        existing.setTopClass("Foo");
        existing.setTopMethod("bar");
        existing.setTopLine(10);
        existing.setCount(10);
        existing.setRecentHits(4);
        existing.setRecentWindowStart(Instant.now());
        existing.setLastSeenAt(Instant.now().minusSeconds(30));

        when(errorRepo.findByProjectIdAndTopClassAndTopMethodAndTopLine("proj1", "Foo", "bar", 10))
                .thenReturn(Optional.of(existing));

        useCase.execute(new IngestErrorUseCase.Input("proj1", "user1", Plan.PRO, basicPayload()));

        // After updateRecentHits, recentHits becomes 5 — spike threshold met
        verify(sendSpikeAlert).execute(any(SendSpikeAlertUseCase.Input.class));
    }

    @Test
    void truncatesOutboundBodyLongerThan10KB() {
        when(errorRepo.findByProjectIdAndTopClassAndTopMethodAndTopLine(any(), any(), any(), anyInt()))
                .thenReturn(Optional.empty());

        String oversizedBody = "x".repeat(15_000);
        Map<String, Object> requestMap = new java.util.HashMap<>();
        requestMap.put("outboundBody", oversizedBody);

        IngestErrorRequest payload = new IngestErrorRequest(
                "java.lang.NullPointerException", "null",
                "at Foo.bar(Foo.java:10)", "Foo", "bar", 10,
                requestMap, null);

        IngestErrorUseCase.Output output = useCase.execute(
                new IngestErrorUseCase.Input("proj1", "user1", Plan.PRO, payload));

        String stored = output.document().getOutboundRequestBodies().get(0);
        assertThat(stored).hasSize(10_240);
    }

    @Test
    void doesNotSendSpikeAlertForFreePlan() {
        ErrorDocument existing = new ErrorDocument();
        existing.setProjectId("proj1");
        existing.setTopClass("Foo");
        existing.setTopMethod("bar");
        existing.setTopLine(10);
        existing.setCount(10);
        existing.setRecentHits(4);
        existing.setRecentWindowStart(Instant.now());
        existing.setLastSeenAt(Instant.now().minusSeconds(30));

        when(errorRepo.findByProjectIdAndTopClassAndTopMethodAndTopLine("proj1", "Foo", "bar", 10))
                .thenReturn(Optional.of(existing));

        useCase.execute(new IngestErrorUseCase.Input("proj1", "user1", Plan.FREE, basicPayload()));

        verify(sendSpikeAlert, never()).execute(any());
    }
}

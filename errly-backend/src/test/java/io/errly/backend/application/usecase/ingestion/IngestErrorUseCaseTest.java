package io.errly.backend.application.usecase.ingestion;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.errly.backend.application.service.BodyMaskingService;
import io.errly.backend.application.usecase.alert.SendNewErrorAlertUseCase;
import io.errly.backend.application.usecase.alert.SendSpikeAlertUseCase;
import io.errly.backend.application.usecase.subscription.EnforceSubscriptionLimitUseCase;
import io.errly.backend.boundaries.IngestErrorRequest;
import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.application.usecase.alert.SendResolvedReturnedAlertUseCase;
import io.errly.backend.domain.ErrorRule;
import io.errly.backend.domain.ErrorRuleStatus;
import io.errly.backend.domain.ErrorAnalysisResult;
import io.errly.backend.domain.ErrorAnalysisStatus;
import io.errly.backend.domain.Plan;
import io.errly.backend.domain.Subscription;
import io.errly.backend.domain.port.ErrorDocumentBodyPort;
import io.errly.backend.domain.port.ErrorDocumentRepositoryPort;
import io.errly.backend.domain.port.ErrorRuleRepositoryPort;
import io.errly.backend.domain.port.LlmServicePort;
import io.errly.backend.domain.port.SubscriptionRepositoryPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.task.TaskExecutor;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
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
    BodyMaskingService bodyMaskingService;
    ErrorRuleRepositoryPort errorRuleRepo;
    SendResolvedReturnedAlertUseCase sendResolvedReturnedAlert;
    SubscriptionRepositoryPort subscriptionRepo;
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
        errorRuleRepo = mock(ErrorRuleRepositoryPort.class);
        sendResolvedReturnedAlert = mock(SendResolvedReturnedAlertUseCase.class);
        subscriptionRepo = mock(SubscriptionRepositoryPort.class);
        when(errorRuleRepo.findBySignature(any(), any(), any())).thenReturn(Optional.empty());
        when(sendResolvedReturnedAlert.execute(any())).thenReturn(new SendResolvedReturnedAlertUseCase.Output());

        when(enforceUseCase.execute(any())).thenReturn(new EnforceSubscriptionLimitUseCase.Output());
        when(sendNewErrorAlert.execute(any())).thenReturn(new SendNewErrorAlertUseCase.Output());
        when(sendSpikeAlert.execute(any())).thenReturn(new SendSpikeAlertUseCase.Output());
        when(errorRepo.save(any())).thenAnswer(i -> i.getArgument(0));
        when(llmService.analyze(any())).thenReturn(ErrorAnalysisResult.skipped());
        when(subscriptionRepo.findByUserId("user1")).thenReturn(Optional.of(subscription("user1", Plan.PRO)));
        when(subscriptionRepo.findByUserId("user42")).thenReturn(Optional.of(subscription("user42", Plan.FREE)));

        bodyMaskingService = new BodyMaskingService(new ObjectMapper());
        useCase = new IngestErrorUseCase(errorRepo, llmService, bodyPort, enforceUseCase,
                sendNewErrorAlert, sendSpikeAlert, taskExecutor, bodyMaskingService,
                errorRuleRepo, sendResolvedReturnedAlert, subscriptionRepo);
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
        when(llmService.analyze(any())).thenReturn(ErrorAnalysisResult.completed(
                "Backend Bug",
                "This error is a null dereference while saving the user. It happens because Foo.bar reaches a required dependency or request field before validating it.",
                "Inspect Foo.bar, confirm which dependency or request field is null at the failing line, and adjust validation or initialization before the dereference.",
                null,
                null,
                "gpt-5.4-mini",
                Instant.parse("2026-04-16T10:15:30Z")
        ));

        IngestErrorUseCase.Output output = useCase.execute(
                new IngestErrorUseCase.Input("proj1", "user1", Plan.PRO, basicPayload()));

        ErrorDocument doc = output.document();
        assertThat(doc.getProjectId()).isEqualTo("proj1");
        assertThat(doc.getExceptionClass()).isEqualTo("java.lang.NullPointerException");
        assertThat(doc.getTopClass()).isEqualTo("Foo");
        assertThat(doc.getTopMethod()).isEqualTo("bar");
        assertThat(doc.getTopLine()).isEqualTo(10);
        assertThat(doc.getAnalysisStatus()).isEqualTo(ErrorAnalysisStatus.COMPLETED);
        assertThat(doc.getAnalysisCategory()).isEqualTo("Backend Bug");
        assertThat(doc.getAnalysisExplanation()).isEqualTo("This error is a null dereference while saving the user. It happens because Foo.bar reaches a required dependency or request field before validating it.");
        assertThat(doc.getAnalysisInvestigationPrompt()).isEqualTo("Inspect Foo.bar, confirm which dependency or request field is null at the failing line, and adjust validation or initialization before the dereference.");
        assertThat(doc.getAnalysisModel()).isEqualTo("gpt-5.4-mini");
        assertThat(doc.getAnalysisGeneratedAt()).isEqualTo(Instant.parse("2026-04-16T10:15:30Z"));
        verify(llmService).analyze(any());
        verify(errorRepo, times(2)).save(any());
    }

    @Test
    void persistsSkippedAnalysisWhenProviderReturnsSkipped() {
        when(errorRepo.findByProjectIdAndTopClassAndTopMethodAndTopLine(any(), any(), any(), anyInt()))
                .thenReturn(Optional.empty());
        when(llmService.analyze(any())).thenReturn(ErrorAnalysisResult.skipped());

        IngestErrorUseCase.Output output = useCase.execute(
                new IngestErrorUseCase.Input("proj1", "user1", Plan.PRO, basicPayload()));

        ErrorDocument doc = output.document();
        assertThat(doc.getAnalysisStatus()).isEqualTo(ErrorAnalysisStatus.SKIPPED);
        assertThat(doc.getAnalysisExplanation()).isNull();
        assertThat(doc.getAnalysis()).isNull();
        verify(llmService).analyze(any());
        verify(errorRepo, times(2)).save(any());
    }

    @Test
    void persistsClientInputAnalysisFieldsWhenAnalysisCategoryIsClientInputError() {
        when(errorRepo.findByProjectIdAndTopClassAndTopMethodAndTopLine(any(), any(), any(), anyInt()))
                .thenReturn(Optional.empty());
        when(llmService.analyze(any())).thenReturn(ErrorAnalysisResult.completed(
                "Client Input Error",
                "The request appears to contain invalid client input that the API rejected during validation.",
                null,
                "The payload likely violates a required field or format expected by this endpoint.",
                "Review the request contract for the endpoint, confirm required fields and formats, and verify the 4xx response clearly explains the invalid input.",
                "gpt-5.4-mini",
                Instant.parse("2026-05-27T12:00:00Z")
        ));

        IngestErrorUseCase.Output output = useCase.execute(
                new IngestErrorUseCase.Input("proj1", "user1", Plan.PRO, basicPayload()));

        ErrorDocument doc = output.document();
        assertThat(doc.getAnalysisCategory()).isEqualTo("Client Input Error");
        assertThat(doc.getAnalysisExplanation()).contains("invalid client input");
        assertThat(doc.getAnalysisInvestigationPrompt()).isNull();
        assertThat(doc.getClientInputLikelyCause()).contains("required field or format");
        assertThat(doc.getClientInputNextCheck()).contains("request contract");
    }

    @Test
    void marksAnalysisAsFailedWhenProviderThrows() {
        when(errorRepo.findByProjectIdAndTopClassAndTopMethodAndTopLine(any(), any(), any(), anyInt()))
                .thenReturn(Optional.empty());
        when(llmService.analyze(any())).thenThrow(new RuntimeException("provider timeout"));

        IngestErrorUseCase.Output output = useCase.execute(
                new IngestErrorUseCase.Input("proj1", "user1", Plan.PRO, basicPayload()));

        ErrorDocument doc = output.document();
        assertThat(doc.getAnalysisStatus()).isEqualTo(ErrorAnalysisStatus.FAILED);
        assertThat(doc.getAnalysisExplanation()).isNull();
        verify(errorRepo, times(2)).save(any());
    }

    @Test
    void marksAnalysisAsFailedWhenProviderReturnsNull() {
        when(errorRepo.findByProjectIdAndTopClassAndTopMethodAndTopLine(any(), any(), any(), anyInt()))
                .thenReturn(Optional.empty());
        when(llmService.analyze(any())).thenReturn(null);

        IngestErrorUseCase.Output output = useCase.execute(
                new IngestErrorUseCase.Input("proj1", "user1", Plan.PRO, basicPayload()));

        ErrorDocument doc = output.document();
        assertThat(doc.getAnalysisStatus()).isEqualTo(ErrorAnalysisStatus.FAILED);
        assertThat(doc.getAnalysisExplanation()).isNull();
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
        verify(llmService, never()).analyze(any());
    }

    @Test
    void callsEnforceSubscriptionLimit() {
        when(errorRepo.findByProjectIdAndTopClassAndTopMethodAndTopLine(any(), any(), any(), anyInt()))
                .thenReturn(Optional.empty());

        useCase.execute(new IngestErrorUseCase.Input("proj1", "user42", Plan.FREE, basicPayload()));

        verify(enforceUseCase).execute(new EnforceSubscriptionLimitUseCase.Input("user42"));
    }

    @Test
    void sendsNewErrorAlertForPaidPlan() {
        when(errorRepo.findByProjectIdAndTopClassAndTopMethodAndTopLine(any(), any(), any(), anyInt()))
                .thenReturn(Optional.empty());

        useCase.execute(new IngestErrorUseCase.Input("proj1", "user1", Plan.PRO, basicPayload()));

        verify(sendNewErrorAlert).execute(any(SendNewErrorAlertUseCase.Input.class));
    }

    @Test
    void sendsNewErrorAlertForFreePlanToo() {
        when(errorRepo.findByProjectIdAndTopClassAndTopMethodAndTopLine(any(), any(), any(), anyInt()))
                .thenReturn(Optional.empty());

        useCase.execute(new IngestErrorUseCase.Input("proj1", "user42", Plan.FREE, basicPayload()));

        verify(sendNewErrorAlert).execute(any(SendNewErrorAlertUseCase.Input.class));
    }

    @Test
    void skipsAiAnalysisForFreePlan() {
        when(errorRepo.findByProjectIdAndTopClassAndTopMethodAndTopLine(any(), any(), any(), anyInt()))
                .thenReturn(Optional.empty());

        IngestErrorUseCase.Output output = useCase.execute(
                new IngestErrorUseCase.Input("proj1", "user42", Plan.FREE, basicPayload()));

        assertThat(output.document().getAnalysisStatus()).isEqualTo(ErrorAnalysisStatus.SKIPPED);
        verify(llmService, never()).analyze(any());
    }

    @Test
    void skipsAiAnalysisWhenMonthlyQuotaIsReached() {
        when(errorRepo.findByProjectIdAndTopClassAndTopMethodAndTopLine(any(), any(), any(), anyInt()))
                .thenReturn(Optional.empty());
        Subscription subscription = subscription("user1", Plan.PRO);
        subscription.setAiAnalysisCountCurrentPeriod(500);
        when(subscriptionRepo.findByUserId("user1")).thenReturn(Optional.of(subscription));

        IngestErrorUseCase.Output output = useCase.execute(
                new IngestErrorUseCase.Input("proj1", "user1", Plan.PRO, basicPayload()));

        assertThat(output.document().getAnalysisStatus()).isEqualTo(ErrorAnalysisStatus.SKIPPED);
        verify(llmService, never()).analyze(any());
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

    private Subscription subscription(String userId, Plan plan) {
        Subscription subscription = new Subscription();
        subscription.setUserId(userId);
        subscription.setPlan(plan);
        subscription.setBillingAnchorDay(1);
        subscription.setCurrentPeriodStart(LocalDate.now());
        subscription.setCurrentPeriodEnd(LocalDate.now().plusMonths(1));
        return subscription;
    }

    @Test
    void truncatesOutboundBodyLongerThan10KB() {
        when(errorRepo.findByProjectIdAndTopClassAndTopMethodAndTopLine(any(), any(), any(), anyInt()))
                .thenReturn(Optional.empty());

        // Build a valid JSON body that exceeds 10KB so truncation happens before masking
        String longValue = "x".repeat(15_000);
        String oversizedBody = "{\"data\":\"" + longValue + "\"}";
        Map<String, Object> requestMap = new java.util.HashMap<>();
        requestMap.put("outboundBody", oversizedBody);

        IngestErrorRequest payload = new IngestErrorRequest(
                "java.lang.NullPointerException", "null",
                "at Foo.bar(Foo.java:10)", "Foo", "bar", 10,
                requestMap, null);

        IngestErrorUseCase.Output output = useCase.execute(
                new IngestErrorUseCase.Input("proj1", "user1", Plan.PRO, payload));

        // After truncation to 10240 chars, the result is not valid JSON → masked as [non-JSON body omitted]
        String stored = output.document().getOutboundRequestBodies().get(0);
        assertThat(stored).isEqualTo("[non-JSON body omitted]");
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

        useCase.execute(new IngestErrorUseCase.Input("proj1", "user42", Plan.FREE, basicPayload()));

        verify(sendSpikeAlert, never()).execute(any());
    }

    @Test
    void masks_sensitive_fields_in_inbound_body_before_saving() {
        ErrorDocument existing = new ErrorDocument();
        existing.setProjectId("proj1");
        existing.setTopClass("Foo");
        existing.setTopMethod("bar");
        existing.setTopLine(1);
        existing.setCount(1);
        existing.setRecentHits(1);
        existing.setRecentWindowStart(Instant.now());
        existing.setLastSeenAt(Instant.now().minusSeconds(60));

        var payload = new IngestErrorRequest(
                "java.lang.Exception", "err", "at Foo.bar(Foo.java:1)",
                "Foo", "bar", 1,
                Map.of("inboundBody", "{\"password\":\"secret\",\"email\":\"a@b.com\"}"),
                null
        );
        when(errorRepo.findByProjectIdAndTopClassAndTopMethodAndTopLine(any(), any(), any(), anyInt()))
                .thenReturn(Optional.of(existing));

        useCase.execute(new IngestErrorUseCase.Input("proj1", "user1", Plan.FREE, payload));

        verify(bodyPort).pushInboundBody(any(), argThat(body ->
                body.contains("[MASKED]") && !body.contains("secret") && body.contains("a@b.com")
        ));
    }

    @Test
    void masks_sensitive_fields_in_outbound_body_before_saving() {
        ErrorDocument existing = new ErrorDocument();
        existing.setProjectId("proj1");
        existing.setTopClass("Foo");
        existing.setTopMethod("bar");
        existing.setTopLine(1);
        existing.setCount(1);
        existing.setRecentHits(1);
        existing.setRecentWindowStart(Instant.now());
        existing.setLastSeenAt(Instant.now().minusSeconds(60));

        var payload = new IngestErrorRequest(
                "java.lang.Exception", "err", "at Foo.bar(Foo.java:1)",
                "Foo", "bar", 1,
                Map.of("outboundBody", "{\"token\":\"abc123\"}"),
                null
        );
        when(errorRepo.findByProjectIdAndTopClassAndTopMethodAndTopLine(any(), any(), any(), anyInt()))
                .thenReturn(Optional.of(existing));

        useCase.execute(new IngestErrorUseCase.Input("proj1", "user1", Plan.FREE, payload));

        verify(bodyPort).pushOutboundBody(any(), argThat(body ->
                body.contains("[MASKED]") && !body.contains("abc123")
        ));
    }

    @Test
    void sets_expiresAt_on_new_error_document() {
        var payload = basicPayload();
        when(errorRepo.findByProjectIdAndTopClassAndTopMethodAndTopLine(any(), any(), any(), anyInt()))
                .thenReturn(Optional.empty());

        var output = useCase.execute(new IngestErrorUseCase.Input("proj1", "user1", Plan.FREE, payload));

        assertThat(output.document().getExpiresAt()).isNotNull();
        assertThat(output.document().getExpiresAt())
                .isAfter(Instant.now().plus(Duration.ofDays(6)));
    }

    @Test
    void sets_expiresAt_based_on_plan_for_pro() {
        var payload = basicPayload();
        when(errorRepo.findByProjectIdAndTopClassAndTopMethodAndTopLine(any(), any(), any(), anyInt()))
                .thenReturn(Optional.empty());

        var output = useCase.execute(new IngestErrorUseCase.Input("proj1", "user1", Plan.PRO, payload));

        assertThat(output.document().getExpiresAt())
                .isAfter(Instant.now().plus(Duration.ofDays(29)));
    }

    @Test
    void descarta_silenciosamente_quando_regra_IGNORED_existe() {
        var rule = new ErrorRule();
        rule.setStatus(ErrorRuleStatus.IGNORED);
        when(errorRuleRepo.findBySignature(any(), any(), any())).thenReturn(Optional.of(rule));

        var output = useCase.execute(new IngestErrorUseCase.Input("proj1", "user1", Plan.FREE, basicPayload()));

        assertThat(output.document()).isNull();
        verify(errorRepo, never()).save(any());
    }

    @Test
    void quando_regra_RESOLVED_deleta_regra_envia_alerta_e_salva_normalmente() {
        var rule = new ErrorRule();
        rule.setId("rule-id-1");
        rule.setStatus(ErrorRuleStatus.RESOLVED);
        when(errorRuleRepo.findBySignature(any(), any(), any())).thenReturn(Optional.of(rule));
        when(errorRepo.findByProjectIdAndTopClassAndTopMethodAndTopLine(any(), any(), any(), anyInt()))
            .thenReturn(Optional.empty());

        useCase.execute(new IngestErrorUseCase.Input("proj1", "user1", Plan.PRO, basicPayload()));

        verify(errorRuleRepo).deleteById("rule-id-1");
        verify(sendResolvedReturnedAlert).execute(any());
        verify(errorRepo, atLeastOnce()).save(any());
    }
}

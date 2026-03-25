package io.errly.backend.service;

import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.Plan;
import io.errly.backend.repository.ErrorDocumentRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.springframework.core.task.SyncTaskExecutor;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ErrorIngestionServiceTest {

    ErrorDocumentRepository repo = mock(ErrorDocumentRepository.class);
    LlmService llm = mock(LlmService.class);
    MongoTemplate mongoTemplate = mock(MongoTemplate.class);
    SyncTaskExecutor taskExecutor = new SyncTaskExecutor();
    AlertService alertService = mock(AlertService.class);
    SubscriptionService subscriptionService = mock(SubscriptionService.class);
    ErrorIngestionService service = new ErrorIngestionService(repo, llm, mongoTemplate, taskExecutor, alertService, subscriptionService);

    @Test
    void createsNewErrorOnFirstOccurrence() {
        when(repo.findByProjectIdAndTopClassAndTopMethodAndTopLine(any(), any(), any(), anyInt()))
            .thenReturn(Optional.empty());
        when(repo.save(any())).thenAnswer(i -> i.getArgument(0));
        when(llm.analyze(any())).thenReturn("LLM analysis result");

        ErrorDocument result = service.ingest("project-1", "user-1", Plan.FREE, buildPayload());

        assertThat(result.getCount()).isEqualTo(1);
        assertThat(result.getAnalysis()).isEqualTo("LLM analysis result");
        assertThat(result.getProjectId()).isEqualTo("project-1");
    }

    @Test
    void incrementsCountOnRepeatedError() {
        ErrorDocument existing = new ErrorDocument();
        existing.setCount(5);
        existing.setProjectId("project-1");
        existing.setTopClass("com.Foo");
        existing.setTopMethod("bar");
        existing.setTopLine(42);

        when(repo.findByProjectIdAndTopClassAndTopMethodAndTopLine("project-1", "com.Foo", "bar", 42))
            .thenReturn(Optional.of(existing));
        when(repo.save(any())).thenAnswer(i -> i.getArgument(0));

        ErrorDocument result = service.ingest("project-1", "user-1", Plan.FREE, buildPayload());

        assertThat(result.getCount()).isEqualTo(6);
        // LLM should NOT be called for repeated errors
        verify(llm, never()).analyze(any());
    }

    @Test
    void setsFirstAndLastSeenAt() {
        when(repo.findByProjectIdAndTopClassAndTopMethodAndTopLine(any(), any(), any(), anyInt()))
            .thenReturn(Optional.empty());
        when(repo.save(any())).thenAnswer(i -> i.getArgument(0));
        when(llm.analyze(any())).thenReturn("analysis");

        ErrorDocument result = service.ingest("project-1", "user-1", Plan.FREE, buildPayload());

        assertThat(result.getFirstSeenAt()).isNotNull();
        assertThat(result.getLastSeenAt()).isNotNull();
    }

    @Test
    void appendsOutboundBodyToNewDocument() {
        when(repo.findByProjectIdAndTopClassAndTopMethodAndTopLine(any(), any(), any(), anyInt()))
            .thenReturn(Optional.empty());
        when(repo.save(any())).thenAnswer(i -> {
            ErrorDocument d = i.getArgument(0);
            d.setId("doc-1");
            return d;
        });
        when(llm.analyze(any())).thenReturn("analysis");

        ErrorDocument result = service.ingest("p1", "user-1", Plan.FREE, buildPayloadWithBody("{\"amount\":50}", null));

        assertThat(result.getOutboundRequestBodies()).containsExactly("{\"amount\":50}");
    }

    @Test
    void appendsInboundBodyToNewDocument() {
        when(repo.findByProjectIdAndTopClassAndTopMethodAndTopLine(any(), any(), any(), anyInt()))
            .thenReturn(Optional.empty());
        when(repo.save(any())).thenAnswer(i -> {
            ErrorDocument d = i.getArgument(0);
            d.setId("doc-1");
            return d;
        });
        when(llm.analyze(any())).thenReturn("analysis");

        ErrorDocument result = service.ingest("p1", "user-1", Plan.FREE, buildPayloadWithBody(null, "{\"user\":\"alice\"}"));

        assertThat(result.getInboundRequestBodies()).containsExactly("{\"user\":\"alice\"}");
    }

    @Test
    void callsAtomicPushOnUpdateWhenOutboundBodyPresent() {
        ErrorDocument existing = existingDoc("doc-1");
        when(repo.findByProjectIdAndTopClassAndTopMethodAndTopLine(any(), any(), any(), anyInt()))
            .thenReturn(Optional.of(existing));
        when(repo.save(any())).thenAnswer(i -> i.getArgument(0));
        when(repo.findById("doc-1")).thenReturn(Optional.of(existing));

        service.ingest("p1", "user-1", Plan.FREE, buildPayloadWithBody("{\"x\":1}", null));

        verify(mongoTemplate).updateFirst(any(Query.class), any(Update.class), eq(ErrorDocument.class));
    }

    @Test
    void doesNotCallAtomicPushWhenNoBody() {
        ErrorDocument existing = existingDoc("doc-1");
        when(repo.findByProjectIdAndTopClassAndTopMethodAndTopLine(any(), any(), any(), anyInt()))
            .thenReturn(Optional.of(existing));
        when(repo.save(any())).thenAnswer(i -> i.getArgument(0));

        service.ingest("p1", "user-1", Plan.FREE, buildPayload()); // no body in payload

        verify(mongoTemplate, never()).updateFirst(any(), any(), eq(ErrorDocument.class));
    }

    @Test
    void triggersBodyPatternAnalysisWhenListReachesTwoEntries() {
        ErrorDocument existing = existingDoc("doc-1");
        existing.getOutboundRequestBodies().add("{\"first\":1}"); // already has 1
        ErrorDocument refreshed = existingDoc("doc-1");
        refreshed.getOutboundRequestBodies().add("{\"first\":1}");
        refreshed.getOutboundRequestBodies().add("{\"second\":2}"); // 2 after push

        when(repo.findByProjectIdAndTopClassAndTopMethodAndTopLine(any(), any(), any(), anyInt()))
            .thenReturn(Optional.of(existing));
        when(repo.save(any())).thenAnswer(i -> i.getArgument(0));
        when(repo.findById("doc-1")).thenReturn(Optional.of(refreshed));

        service.ingest("p1", "user-1", Plan.FREE, buildPayloadWithBody("{\"second\":2}", null));

        verify(mongoTemplate, atLeastOnce()).updateFirst(
            any(Query.class),
            argThat(u -> u.toString().contains("bodyPatternAnalysis")),
            eq(ErrorDocument.class)
        );
    }

    @Test
    void suppressesAlertsForFreePlan() {
        when(repo.findByProjectIdAndTopClassAndTopMethodAndTopLine(any(), any(), any(), anyInt()))
            .thenReturn(Optional.empty());
        when(repo.save(any())).thenAnswer(i -> i.getArgument(0));
        when(llm.analyze(any())).thenReturn("analysis");

        service.ingest("project-1", "user-1", Plan.FREE, buildPayload());

        verify(alertService, never()).onNewError(any(), any());
    }

    @Test
    void sendsAlertsForProPlan() {
        when(repo.findByProjectIdAndTopClassAndTopMethodAndTopLine(any(), any(), any(), anyInt()))
            .thenReturn(Optional.empty());
        when(repo.save(any())).thenAnswer(i -> i.getArgument(0));
        when(llm.analyze(any())).thenReturn("analysis");

        service.ingest("project-1", "user-1", Plan.PRO, buildPayload());

        verify(alertService).onNewError(any(), any());
    }

    private ErrorDocument existingDoc(String id) {
        ErrorDocument d = new ErrorDocument();
        d.setId(id);
        d.setCount(1);
        d.setProjectId("p1");
        d.setTopClass("com.Foo");
        d.setTopMethod("bar");
        d.setTopLine(42);
        d.setFirstSeenAt(java.time.Instant.now());
        d.setLastSeenAt(java.time.Instant.now());
        return d;
    }

    private Map<String, Object> buildPayloadWithBody(String outboundBody, String inboundBody) {
        java.util.HashMap<String, Object> map = new java.util.HashMap<>(buildPayload());
        java.util.HashMap<String, Object> request = new java.util.HashMap<>();
        if (outboundBody != null) request.put("outboundBody", outboundBody);
        if (inboundBody  != null) request.put("inboundBody",  inboundBody);
        map.put("request", request);
        return map;
    }

    private Map<String, Object> buildPayload() {
        return Map.of(
            "exceptionClass", "java.lang.RuntimeException",
            "message", "boom",
            "stacktrace", "java.lang.RuntimeException: boom\n\tat com.Foo.bar(Foo.java:42)",
            "topClass", "com.Foo",
            "topMethod", "bar",
            "topLine", 42,
            "timestamp", Instant.now().toString()
        );
    }
}

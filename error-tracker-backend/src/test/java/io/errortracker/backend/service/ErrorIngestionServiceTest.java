package io.errortracker.backend.service;

import io.errortracker.backend.domain.ErrorDocument;
import io.errortracker.backend.repository.ErrorDocumentRepository;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ErrorIngestionServiceTest {

    ErrorDocumentRepository repo = mock(ErrorDocumentRepository.class);
    LlmService llm = mock(LlmService.class);
    ErrorIngestionService service = new ErrorIngestionService(repo, llm);

    @Test
    void createsNewErrorOnFirstOccurrence() {
        when(repo.findByProjectIdAndTopClassAndTopMethodAndTopLine(any(), any(), any(), anyInt()))
            .thenReturn(Optional.empty());
        when(repo.save(any())).thenAnswer(i -> i.getArgument(0));
        when(llm.analyze(any())).thenReturn("LLM analysis result");

        ErrorDocument result = service.ingest("project-1", buildPayload());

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

        ErrorDocument result = service.ingest("project-1", buildPayload());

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

        ErrorDocument result = service.ingest("project-1", buildPayload());

        assertThat(result.getFirstSeenAt()).isNotNull();
        assertThat(result.getLastSeenAt()).isNotNull();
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

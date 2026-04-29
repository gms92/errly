package io.errly.backend.infrastructure.llm;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.errly.backend.domain.ErrorAnalysisResult;
import io.errly.backend.domain.ErrorAnalysisStatus;
import io.errly.backend.domain.ErrorDocument;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpEntity;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestTemplate;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class OpenAiLlmServiceTest {

    private final OpenAiResponsesClient client = mock(OpenAiResponsesClient.class);
    private final ErrorAnalysisPromptFactory promptFactory;
    private final ErrorAnalysisValidator validator;

    OpenAiLlmServiceTest() {
        LlmProperties properties = new LlmProperties(
                true,
                "openai",
                "gpt-5.4-mini",
                "https://api.openai.com/v1",
                "test-key",
                4000,
                4000
        );
        this.promptFactory = new ErrorAnalysisPromptFactory(properties);
        this.validator = new ErrorAnalysisValidator(new ObjectMapper());
    }

    @Test
    void returnsSkippedWhenFeatureIsDisabled() {
        OpenAiLlmService service = new OpenAiLlmService(
                new LlmProperties(false, "openai", "gpt-5.4-mini", "https://api.openai.com/v1", "test-key", 4000, 4000),
                promptFactory,
                validator,
                client
        );

        ErrorAnalysisResult result = service.analyze(sampleError());

        assertThat(result.status()).isEqualTo(ErrorAnalysisStatus.SKIPPED);
        verify(client, never()).createResponse(any());
    }

    @Test
    void returnsSkippedWhenApiKeyIsMissing() {
        OpenAiLlmService service = new OpenAiLlmService(
                new LlmProperties(true, "openai", "gpt-5.4-mini", "https://api.openai.com/v1", "   ", 4000, 4000),
                promptFactory,
                validator,
                client
        );

        ErrorAnalysisResult result = service.analyze(sampleError());

        assertThat(result.status()).isEqualTo(ErrorAnalysisStatus.SKIPPED);
        verify(client, never()).createResponse(any());
    }

    @Test
    void returnsCompletedResultWhenClientReturnsValidJson() {
        when(client.createResponse(any())).thenReturn("""
                {
                  "summary": "Null dereference while saving user",
                  "probableRootCause": "A dependency was null before validation",
                  "alternativeHypotheses": ["Repository bean is missing"],
                  "observedEvidence": ["Stacktrace shows Foo.bar"],
                  "validationSteps": ["Check the injected bean"],
                  "suggestedFix": ["Add a null guard"],
                  "confidence": "medium"
                }
                """);

        OpenAiLlmService service = new OpenAiLlmService(
                new LlmProperties(true, "openai", "gpt-5.4-mini", "https://api.openai.com/v1", "test-key", 4000, 4000),
                promptFactory,
                validator,
                client
        );

        ErrorAnalysisResult result = service.analyze(sampleError());

        assertThat(result.status()).isEqualTo(ErrorAnalysisStatus.COMPLETED);
        assertThat(result.summary()).isEqualTo("Null dereference while saving user");
        assertThat(result.probableRootCause()).isEqualTo("A dependency was null before validation");
        assertThat(result.alternativeHypotheses()).containsExactly("Repository bean is missing");
        assertThat(result.observedEvidence()).containsExactly("Stacktrace shows Foo.bar");
        assertThat(result.validationSteps()).containsExactly("Check the injected bean");
        assertThat(result.suggestedFix()).containsExactly("Add a null guard");
        assertThat(result.confidence()).isEqualTo("medium");
        assertThat(result.model()).isEqualTo("gpt-5.4-mini");
        assertThat(result.generatedAt()).isNotNull();
    }

    @Test
    void returnsFailedResultWhenValidatorRejectsClientResponse() {
        when(client.createResponse(any())).thenReturn("not json");

        OpenAiLlmService service = new OpenAiLlmService(
                new LlmProperties(true, "openai", "gpt-5.4-mini", "https://api.openai.com/v1", "test-key", 4000, 4000),
                promptFactory,
                validator,
                client
        );

        ErrorAnalysisResult result = service.analyze(sampleError());

        assertThat(result.status()).isEqualTo(ErrorAnalysisStatus.FAILED);
        assertThat(result.summary()).isNull();
    }

    @Test
    void returnsFailedResultWhenClientThrows() {
        when(client.createResponse(any())).thenThrow(new RuntimeException("provider timeout"));

        OpenAiLlmService service = new OpenAiLlmService(
                new LlmProperties(true, "openai", "gpt-5.4-mini", "https://api.openai.com/v1", "test-key", 4000, 4000),
                promptFactory,
                validator,
                client
        );

        ErrorAnalysisResult result = service.analyze(sampleError());

        assertThat(result.status()).isEqualTo(ErrorAnalysisStatus.FAILED);
        assertThat(result.summary()).isNull();
    }

    @Test
    void returnsFailedResultWhenClientSeesProviderErrorPayload() {
        RestTemplate restTemplate = mock(RestTemplate.class);
        when(restTemplate.postForEntity(any(String.class), any(HttpEntity.class), org.mockito.ArgumentMatchers.eq(String.class)))
                .thenReturn(ResponseEntity.ok("""
                        {
                          "error": {
                            "code": "rate_limit_exceeded",
                            "message": "Rate limit reached"
                          }
                        }
                        """));

        LlmProperties properties = new LlmProperties(
                true,
                "openai",
                "gpt-5.4-mini",
                "https://api.openai.com/v1",
                "test-key",
                4000,
                4000
        );
        OpenAiResponsesClient realClient = new OpenAiResponsesClient(restTemplate, properties, new ObjectMapper());
        OpenAiLlmService service = new OpenAiLlmService(properties, promptFactory, validator, realClient);

        ErrorAnalysisResult result = service.analyze(sampleError());

        assertThat(result.status()).isEqualTo(ErrorAnalysisStatus.FAILED);
        assertThat(result.summary()).isNull();
    }

    private ErrorDocument sampleError() {
        ErrorDocument error = new ErrorDocument();
        error.setExceptionClass("java.lang.NullPointerException");
        error.setMessage("null");
        error.setStacktrace("at Foo.bar(Foo.java:10)");
        error.setTopClass("Foo");
        error.setTopMethod("bar");
        error.setTopLine(10);
        error.setAnalysisGeneratedAt(Instant.parse("2026-04-16T10:15:30Z"));
        return error;
    }
}

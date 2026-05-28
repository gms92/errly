package io.errly.backend.infrastructure.llm;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpEntity;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestTemplate;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class OpenAiResponsesClientTest {

    @Test
    void createResponseSendsThreeFieldAnalysisSchema() {
        RestTemplate restTemplate = mock(RestTemplate.class);
        when(restTemplate.postForEntity(any(String.class), any(HttpEntity.class), eq(String.class)))
                .thenAnswer(invocation -> {
                    HttpEntity<?> entity = invocation.getArgument(1);
                    Map<?, ?> body = (Map<?, ?>) entity.getBody();
                    Map<?, ?> text = (Map<?, ?>) body.get("text");
                    Map<?, ?> format = (Map<?, ?>) text.get("format");
                    Map<?, ?> schema = (Map<?, ?>) format.get("schema");
                    Map<?, ?> properties = (Map<?, ?>) schema.get("properties");
                    List<?> required = (List<?>) schema.get("required");

                    assertThat(properties.keySet().stream().map(String::valueOf).collect(Collectors.toSet()))
                            .containsExactlyInAnyOrder("category", "explanation", "investigationPrompt", "clientInputLikelyCause", "clientInputNextCheck");
                    assertThat(required.stream().map(String::valueOf).toList())
                            .containsExactly("category", "explanation", "investigationPrompt", "clientInputLikelyCause", "clientInputNextCheck");

                    return ResponseEntity.ok("""
                            {
                              "output_text": "{\\\"category\\\":\\\"Backend Bug\\\",\\\"explanation\\\":\\\"x\\\",\\\"investigationPrompt\\\":\\\"y\\\",\\\"clientInputLikelyCause\\\":\\\"\\\",\\\"clientInputNextCheck\\\":\\\"\\\"}"
                            }
                            """);
                });

        LlmProperties properties = new LlmProperties(
                true,
                "openai",
                "gpt-5.4-mini",
                "https://api.openai.com/v1",
                "test-key",
                4000,
                4000
        );
        OpenAiResponsesClient client = new OpenAiResponsesClient(restTemplate, properties, new ObjectMapper());

        String response = client.createResponse("prompt");

        assertThat(response).isEqualTo("{\"category\":\"Backend Bug\",\"explanation\":\"x\",\"investigationPrompt\":\"y\",\"clientInputLikelyCause\":\"\",\"clientInputNextCheck\":\"\"}");
    }
}

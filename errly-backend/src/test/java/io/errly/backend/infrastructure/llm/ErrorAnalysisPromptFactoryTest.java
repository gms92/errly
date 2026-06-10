package io.errly.backend.infrastructure.llm;

import io.errly.backend.domain.ErrorDocument;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ErrorAnalysisPromptFactoryTest {

    @Test
    void buildIncludesEnglishInstructionsJsonContextAndTruncatedStacktrace() {
        ErrorDocument error = new ErrorDocument();
        error.setExceptionClass("java.lang.NullPointerException");
        error.setMessage("MESSAGE-".repeat(200));
        error.setTopClass("Foo".repeat(120));
        error.setTopMethod("bar".repeat(120));
        error.setTopLine(10);
        error.setStacktrace("STACKTRACE-".repeat(400));
        error.setRequest(Map.of(
                "endpoint", "/users/" + "segment-".repeat(60),
                "method", "POST",
                "headers", Map.of("Authorization", "Bearer " + "TOKEN-".repeat(200))
        ));
        error.setJvm(Map.of("javaVersion", "17".repeat(200), "heap", "X".repeat(400)));
        error.setOutboundRequestBodies(List.of("OUTBOUND-".repeat(400)));
        error.setInboundRequestBodies(List.of("INBOUND-".repeat(400)));

        LlmProperties properties = new LlmProperties(true, "openai", "gpt-5.4-mini", "https://api.openai.com/v1", "test-key", 4000, 3000);
        ErrorAnalysisPromptFactory factory = new ErrorAnalysisPromptFactory(properties);

        String prompt = factory.build(error);

        assertThat(prompt).containsIgnoringCase("always respond in English");
        assertThat(prompt).contains("category, whatIsIt, whyItHappened, investigationPrompt");
        assertThat(prompt).doesNotContain("summary, probableRootCause");
        assertThat(prompt).contains("\"exceptionClass\":\"java.lang.NullPointerException\"");
        assertThat(prompt).contains("\"topLine\":10");
        assertThat(prompt).contains("\"request\"");
        assertThat(prompt).contains("\"jvm\"");
        assertThat(prompt).contains("\"outboundRequestBodies\"");
        assertThat(prompt).contains("\"inboundRequestBodies\"");
        assertThat(prompt).contains("STACKTRACE-STACKTRACE-");
        assertThat(prompt).doesNotContain("STACKTRACE-".repeat(400));
        assertThat(prompt).doesNotContain("MESSAGE-".repeat(200));
        assertThat(prompt).doesNotContain("TOKEN-".repeat(200));
        assertThat(prompt).doesNotContain("OUTBOUND-".repeat(400));
        assertThat(prompt).doesNotContain("INBOUND-".repeat(400));
        assertThat(prompt.length()).isLessThanOrEqualTo(3000);
    }

    @Test
    void buildIncludesLikelyCategoryGuidanceForValidationErrors() {
        ErrorDocument error = new ErrorDocument();
        error.setExceptionClass("org.springframework.web.bind.MethodArgumentNotValidException");
        error.setMessage("Validation failed for argument [0] on field body");
        error.setTopClass("io.spring.api.ArticlesApi");
        error.setTopMethod("createArticle");
        error.setTopLine(42);

        LlmProperties properties = new LlmProperties(true, "openai", "gpt-5.4-mini", "https://api.openai.com/v1", "test-key", 4000, 3000);
        ErrorAnalysisPromptFactory factory = new ErrorAnalysisPromptFactory(properties);

        String prompt = factory.build(error);

        assertThat(prompt).contains("Client Input Error");
        assertThat(prompt).contains("request contract");
        assertThat(prompt).contains("whatIsIt");
        assertThat(prompt).contains("whyItHappened");
        assertThat(prompt).doesNotContain("clientInputLikelyCause");
        assertThat(prompt).doesNotContain("clientInputNextCheck");
        assertThat(prompt).contains("do not invent exact invalid fields without evidence");
        assertThat(prompt).contains("\"likelyCategory\":\"Client Input Error\"");
    }

    @Test
    void buildFailsFastWhenMaxInputCharsIsBelowFixedPromptOverhead() {
        ErrorDocument error = new ErrorDocument();
        LlmProperties properties = new LlmProperties(true, "openai", "gpt-5.4-mini", "https://api.openai.com/v1", "test-key", 4000, 10);
        ErrorAnalysisPromptFactory factory = new ErrorAnalysisPromptFactory(properties);

        assertThatThrownBy(() -> factory.build(error))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("max-input-chars is too small for the fixed prompt overhead");
    }
}

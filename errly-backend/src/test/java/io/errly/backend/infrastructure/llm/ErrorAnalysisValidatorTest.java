package io.errly.backend.infrastructure.llm;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.errly.backend.domain.ErrorAnalysisResult;
import io.errly.backend.domain.ErrorAnalysisStatus;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ErrorAnalysisValidatorTest {

    private final ErrorAnalysisValidator validator = new ErrorAnalysisValidator(new ObjectMapper());

    @Test
    void parseAcceptsStrictValidJson() {
        ErrorAnalysisResult result = validator.parse("""
                {
                  "summary": "Null dereference while saving user",
                  "probableRootCause": "A dependency was null before validation",
                  "alternativeHypotheses": [" Repository bean is missing "],
                  "observedEvidence": [" Stacktrace shows Foo.bar "],
                  "validationSteps": [" Check the injected bean "],
                  "suggestedFix": [" Add a null guard "],
                  "confidence": "medium"
                }
                """);

        assertThat(result.status()).isEqualTo(ErrorAnalysisStatus.COMPLETED);
        assertThat(result.summary()).isEqualTo("Null dereference while saving user");
        assertThat(result.probableRootCause()).isEqualTo("A dependency was null before validation");
        assertThat(result.alternativeHypotheses()).containsExactly("Repository bean is missing");
        assertThat(result.observedEvidence()).containsExactly("Stacktrace shows Foo.bar");
        assertThat(result.validationSteps()).containsExactly("Check the injected bean");
        assertThat(result.suggestedFix()).containsExactly("Add a null guard");
        assertThat(result.confidence()).isEqualTo("medium");
    }

    @Test
    void parseRejectsMissingRequiredField() {
        assertThatThrownBy(() -> validator.parse("""
                {
                  "summary": "x",
                  "probableRootCause": "y",
                  "observedEvidence": [],
                  "validationSteps": [],
                  "suggestedFix": [],
                  "confidence": "medium"
                }
                """))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("alternativeHypotheses");
    }

    @Test
    void parseRejectsInvalidConfidence() {
        assertThatThrownBy(() -> validator.parse("""
                {
                  "summary": "x",
                  "probableRootCause": "y",
                  "alternativeHypotheses": [],
                  "observedEvidence": [],
                  "validationSteps": [],
                  "suggestedFix": [],
                  "confidence": "very-high"
                }
                """))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("confidence");
    }

    @Test
    void parseRejectsBlankArrayItems() {
        assertThatThrownBy(() -> validator.parse("""
                {
                  "summary": "x",
                  "probableRootCause": "y",
                  "alternativeHypotheses": [" "],
                  "observedEvidence": [],
                  "validationSteps": [],
                  "suggestedFix": [],
                  "confidence": "medium"
                }
                """))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("alternativeHypotheses");
    }
}

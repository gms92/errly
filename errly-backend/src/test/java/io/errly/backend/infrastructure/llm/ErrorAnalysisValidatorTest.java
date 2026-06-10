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
                  "category": "Backend Bug",
                  "whatIsIt": "The error is a null dereference while saving the user.",
                  "whyItHappened": "It happens because the service accesses a dependency before validating it.",
                  "investigationPrompt": "Investigate the null path in Foo.bar, confirm which dependency is null, and adjust validation or initialization before dereferencing it."
                }
                """);

        assertThat(result.status()).isEqualTo(ErrorAnalysisStatus.COMPLETED);
        assertThat(result.category()).isEqualTo("Backend Bug");
        assertThat(result.whatIsIt()).isEqualTo("The error is a null dereference while saving the user.");
        assertThat(result.whyItHappened()).isEqualTo("It happens because the service accesses a dependency before validating it.");
        assertThat(result.investigationPrompt()).isEqualTo("Investigate the null path in Foo.bar, confirm which dependency is null, and adjust validation or initialization before dereferencing it.");
    }

    @Test
    void parseRejectsMissingRequiredField() {
        assertThatThrownBy(() -> validator.parse("""
                {
                  "category": "Backend Bug",
                  "whatIsIt": "x",
                  "whyItHappened": "y"
                }
                """))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("investigationPrompt");
    }

    @Test
    void parseRejectsUnknownField() {
        assertThatThrownBy(() -> validator.parse("""
                {
                  "category": "Backend Bug",
                  "whatIsIt": "x",
                  "whyItHappened": "y",
                  "investigationPrompt": "y",
                  "confidence": "very-high"
                }
                """))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("confidence");
    }

    @Test
    void parseRejectsBlankTextField() {
        assertThatThrownBy(() -> validator.parse("""
                {
                  "category": "Backend Bug",
                  "whatIsIt": " ",
                  "whyItHappened": "y",
                  "investigationPrompt": "y"
                }
                """))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("whatIsIt");
    }

    @Test
    void parseRejectsUnknownCategory() {
        assertThatThrownBy(() -> validator.parse("""
                {
                  "category": "Random Failure",
                  "whatIsIt": "x",
                  "whyItHappened": "y",
                  "investigationPrompt": "y"
                }
                """))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("category");
    }

    @Test
    void parseAcceptsClientInputErrorWithoutInvestigationPrompt() {
        ErrorAnalysisResult result = validator.parse("""
                {
                  "category": "Client Input Error",
                  "whatIsIt": "The request appears to contain invalid client input rejected during validation.",
                  "whyItHappened": "The payload likely does not match the endpoint contract or validation rules."
                }
                """);

        assertThat(result.category()).isEqualTo("Client Input Error");
        assertThat(result.whatIsIt()).contains("invalid client input");
        assertThat(result.whyItHappened()).contains("endpoint contract");
        assertThat(result.investigationPrompt()).isNull();
    }
}

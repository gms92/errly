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
                  "explanation": "The error is a null dereference while saving the user. It happens because the service accesses a dependency before validating it.",
                  "investigationPrompt": "Investigate the null path in Foo.bar, confirm which dependency is null, and adjust validation or initialization before dereferencing it.",
                  "clientInputLikelyCause": "",
                  "clientInputNextCheck": ""
                }
                """);

        assertThat(result.status()).isEqualTo(ErrorAnalysisStatus.COMPLETED);
        assertThat(result.category()).isEqualTo("Backend Bug");
        assertThat(result.explanation()).isEqualTo("The error is a null dereference while saving the user. It happens because the service accesses a dependency before validating it.");
        assertThat(result.investigationPrompt()).isEqualTo("Investigate the null path in Foo.bar, confirm which dependency is null, and adjust validation or initialization before dereferencing it.");
        assertThat(result.clientInputLikelyCause()).isNull();
        assertThat(result.clientInputNextCheck()).isNull();
    }

    @Test
    void parseRejectsMissingRequiredField() {
        assertThatThrownBy(() -> validator.parse("""
                {
                  "category": "Backend Bug",
                  "explanation": "x",
                  "clientInputLikelyCause": "",
                  "clientInputNextCheck": ""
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
                  "explanation": "x",
                  "investigationPrompt": "y",
                  "clientInputLikelyCause": "",
                  "clientInputNextCheck": "",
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
                  "explanation": " ",
                  "investigationPrompt": "y",
                  "clientInputLikelyCause": "",
                  "clientInputNextCheck": ""
                }
                """))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("explanation");
    }

    @Test
    void parseRejectsUnknownCategory() {
        assertThatThrownBy(() -> validator.parse("""
                {
                  "category": "Random Failure",
                  "explanation": "x",
                  "investigationPrompt": "y",
                  "clientInputLikelyCause": "",
                  "clientInputNextCheck": ""
                }
                """))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("category");
    }

    @Test
    void parseAcceptsClientInputErrorWithoutInvestigationPromptAndWithClientInputSections() {
        ErrorAnalysisResult result = validator.parse("""
                {
                  "category": "Client Input Error",
                  "explanation": "The request appears to contain invalid client input rejected during validation.",
                  "investigationPrompt": "",
                  "clientInputLikelyCause": "A required field or format likely does not match the endpoint contract.",
                  "clientInputNextCheck": "Review the endpoint contract, validation rules, and the 4xx response returned to the client."
                }
                """);

        assertThat(result.category()).isEqualTo("Client Input Error");
        assertThat(result.investigationPrompt()).isNull();
        assertThat(result.clientInputLikelyCause()).contains("endpoint contract");
        assertThat(result.clientInputNextCheck()).contains("4xx response");
    }
}

package io.errly.backend.infrastructure.llm;

import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.port.LlmServicePort;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@ConditionalOnMissingBean(name = "realLlmService")
public class StubLlmService implements LlmServicePort {

    @Override
    public String analyze(ErrorDocument error) {
        return String.format(
            "Exception %s occurred in %s.%s() at line %d. Message: %s. " +
            "This is a stub analysis — wire a real LLM to get proper diagnostics.",
            error.getExceptionClass(),
            error.getTopClass(),
            error.getTopMethod(),
            error.getTopLine(),
            error.getMessage()
        );
    }

    @Override
    public String analyzeBodyPattern(List<String> bodies) {
        return "Body pattern analysis unavailable — stub LLM active.";
    }
}

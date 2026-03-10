package io.errortracker.backend.service;

import io.errortracker.backend.domain.ErrorDocument;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.stereotype.Service;

@Service
@ConditionalOnMissingBean(name = "realLlmService")
public class StubLlmService implements LlmService {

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
}

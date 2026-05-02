package io.errly.backend.infrastructure.llm;

import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.ErrorAnalysisResult;
import io.errly.backend.domain.port.LlmServicePort;

import java.util.List;

public class StubLlmService implements LlmServicePort {

    @Override
    public ErrorAnalysisResult analyze(ErrorDocument error) {
        return ErrorAnalysisResult.skipped();
    }

    @Override
    public String analyzeBodyPattern(List<String> bodies) {
        return "Body pattern analysis unavailable — stub LLM active.";
    }
}

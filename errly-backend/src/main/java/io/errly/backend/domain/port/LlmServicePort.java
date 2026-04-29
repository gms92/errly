package io.errly.backend.domain.port;

import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.ErrorAnalysisResult;
import java.util.List;

public interface LlmServicePort {
    ErrorAnalysisResult analyze(ErrorDocument error);
    default String analyzeBodyPattern(List<String> bodies) { return null; }
}

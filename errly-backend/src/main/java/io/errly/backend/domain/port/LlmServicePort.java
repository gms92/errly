package io.errly.backend.domain.port;

import io.errly.backend.domain.ErrorDocument;
import java.util.List;

public interface LlmServicePort {
    String analyze(ErrorDocument error);
    default String analyzeBodyPattern(List<String> bodies) { return null; }
}

package io.errly.backend.service;

import io.errly.backend.domain.ErrorDocument;
import java.util.List;

public interface LlmService {
    String analyze(ErrorDocument error);

    default String analyzeBodyPattern(List<String> bodies) {
        return null;
    }
}

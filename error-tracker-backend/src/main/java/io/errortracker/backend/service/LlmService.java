package io.errortracker.backend.service;

import io.errortracker.backend.domain.ErrorDocument;
import java.util.List;

public interface LlmService {
    String analyze(ErrorDocument error);

    default String analyzeBodyPattern(List<String> bodies) {
        return null;
    }
}

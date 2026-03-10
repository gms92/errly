package io.errortracker.backend.service;

import io.errortracker.backend.domain.ErrorDocument;

public interface LlmService {
    String analyze(ErrorDocument error);
}

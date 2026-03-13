package io.errortracker.backend.service;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.assertj.core.api.Assertions.assertThat;

class StubLlmServiceTest {

    StubLlmService stub = new StubLlmService();

    @Test
    void analyzeBodyPatternReturnsNonEmptyString() {
        String result = stub.analyzeBodyPattern(List.of("{\"amount\":10}", "{\"amount\":20}"));
        assertThat(result).isNotNull().isNotEmpty();
    }
}

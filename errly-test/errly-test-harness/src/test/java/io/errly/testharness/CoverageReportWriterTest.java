package io.errly.testharness;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class CoverageReportWriterTest {

    @Test
    void writesJsonAndConsoleSummary() throws Exception {
        ScenarioDefinition scenario = new ScenarioDefinition(
                "async-1", "spring-boot3", CaptureChannel.ASYNC, 10, Duration.ofSeconds(2));
        ScenarioResult result = ScenarioResult.failed(scenario, 6, "collector timeout");

        CoverageReport report = new CoverageReport(
                20,
                16,
                "80%",
                Map.of("spring-boot3", "80%"),
                Map.of("async", "60%"),
                Map.of("async-1", 4),
                List.of(result));

        String json = CoverageReportWriter.toJson(report);
        assertThat(json).contains("\"overallCoverage\":\"80%\"");
        assertThat(json).contains("\"totalMissed\":4");

        String console = CoverageReportWriter.toConsole(report);
        assertThat(console).contains("16/20").contains("80%");
        assertThat(console).contains("async-1 [spring-boot3]: 6/10 (collector timeout)");
    }
}

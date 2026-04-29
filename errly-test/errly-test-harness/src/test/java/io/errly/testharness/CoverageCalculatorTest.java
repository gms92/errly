package io.errly.testharness;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;

class CoverageCalculatorTest {

    @Test
    void calculatesOverallFixtureAndChannelCoverage() {
        ScenarioDefinition httpScenario = new ScenarioDefinition(
                "http-1", "spring-boot3", CaptureChannel.HTTP_MVC, 10, Duration.ofSeconds(2));
        ScenarioDefinition asyncScenario = new ScenarioDefinition(
                "async-1", "spring-boot3", CaptureChannel.ASYNC, 10, Duration.ofSeconds(2));

        List<ScenarioResult> results = List.of(
                ScenarioResult.completed(httpScenario, 10),
                ScenarioResult.completed(asyncScenario, 6));

        CoverageReport report = CoverageCalculator.calculate(results);

        assertThat(report.overallReceived()).isEqualTo(16);
        assertThat(report.overallExpected()).isEqualTo(20);
        assertThat(report.totalMissed()).isEqualTo(4);
        assertThat(report.overallCoverage()).isEqualTo("80%");
        assertThat(report.fixtureCoverage()).containsEntry("spring-boot3", "80%");
        assertThat(report.channelCoverage()).containsEntry("http_mvc", "100%");
        assertThat(report.channelCoverage()).containsEntry("async", "60%");
    }
}

package io.errly.testharness;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class FixtureRunnerTest {

    @Test
    void buildsScenarioResultsAndCoverageReport() throws Exception {
        ScenarioDefinition scenario = new ScenarioDefinition(
                "http-1", "spring-boot3", CaptureChannel.HTTP_MVC, 1, Duration.ofSeconds(1));

        List<ScenarioResult> results = List.of(ScenarioResult.completed(scenario, 1));

        CoverageReport report = FixtureRunner.run(results);

        assertThat(report.overallCoverage()).isEqualTo("100%");
        assertThat(report.totalMissed()).isEqualTo(0);
        assertThat(report.fixtureCoverage()).containsEntry("spring-boot3", "100%");
        assertThat(report.channelCoverage()).containsEntry("http_mvc", "100%");
        assertThat(FixtureRunner.consoleReport(results)).contains("overall");
        assertThat(FixtureRunner.jsonReport(results)).contains("\"overallCoverage\"");
    }

    @Test
    void reportsNoEventCapturedWhenCountStaysZero() {
        ScenarioDefinition scenario = new ScenarioDefinition(
                "async-1", "spring-boot3", CaptureChannel.ASYNC, 1, Duration.ofMillis(150));

        ScenarioResult result = FixtureRunner.awaitScenario(scenario, () -> 0);

        assertThat(result.receivedEvents()).isEqualTo(0);
        assertThat(result.failureReason()).isEqualTo("no event captured");
    }

    @Test
    void reportsCollectorTimeoutWhenPartialEventsReceived() {
        ScenarioDefinition scenario = new ScenarioDefinition(
                "http-2", "spring-boot3", CaptureChannel.HTTP_MVC, 5, Duration.ofMillis(150));

        ScenarioResult result = FixtureRunner.awaitScenario(scenario, () -> 2);

        assertThat(result.receivedEvents()).isEqualTo(2);
        assertThat(result.failureReason()).isEqualTo("collector timeout");
    }
}

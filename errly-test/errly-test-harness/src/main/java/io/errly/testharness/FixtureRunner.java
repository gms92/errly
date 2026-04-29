package io.errly.testharness;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.function.IntSupplier;

public final class FixtureRunner {

    private FixtureRunner() {
    }

    public static CoverageReport run(List<ScenarioResult> results) {
        return CoverageCalculator.calculate(results);
    }

    public static ScenarioResult awaitScenario(ScenarioDefinition scenario, IntSupplier countSupplier) {
        Instant deadline = Instant.now().plus(scenario.timeout());
        int received = countSupplier.getAsInt();
        while (Instant.now().isBefore(deadline) && received < scenario.expectedEvents()) {
            sleep(Duration.ofMillis(100));
            received = countSupplier.getAsInt();
        }

        if (received >= scenario.expectedEvents()) {
            return ScenarioResult.completed(scenario, received);
        }
        String reason = received == 0 ? "no event captured" : "collector timeout";
        return ScenarioResult.failed(scenario, received, reason);
    }

    public static String jsonReport(List<ScenarioResult> results) throws Exception {
        return CoverageReportWriter.toJson(run(results));
    }

    public static String consoleReport(List<ScenarioResult> results) {
        return Instant.now() + System.lineSeparator() + CoverageReportWriter.toConsole(run(results));
    }

    private static void sleep(Duration duration) {
        try {
            Thread.sleep(duration.toMillis());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting for scenario completion", e);
        }
    }
}

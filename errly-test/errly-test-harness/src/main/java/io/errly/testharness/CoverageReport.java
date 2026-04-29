package io.errly.testharness;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public final class CoverageReport {

    private final int overallExpected;
    private final int overallReceived;
    private final int totalMissed;
    private final String overallCoverage;
    private final Map<String, String> fixtureCoverage;
    private final Map<String, String> channelCoverage;
    private final Map<String, Integer> missedByScenario;
    private final List<ScenarioResult> scenarioResults;
    private final Instant runAt;

    public CoverageReport(
            int overallExpected,
            int overallReceived,
            String overallCoverage,
            Map<String, String> fixtureCoverage,
            Map<String, String> channelCoverage,
            Map<String, Integer> missedByScenario,
            List<ScenarioResult> scenarioResults) {
        this(
                overallExpected,
                overallReceived,
                overallCoverage,
                fixtureCoverage,
                channelCoverage,
                missedByScenario,
                scenarioResults,
                Instant.now());
    }

    public CoverageReport(
            int overallExpected,
            int overallReceived,
            String overallCoverage,
            Map<String, String> fixtureCoverage,
            Map<String, String> channelCoverage,
            Map<String, Integer> missedByScenario,
            List<ScenarioResult> scenarioResults,
            Instant runAt) {
        this.overallExpected = overallExpected;
        this.overallReceived = overallReceived;
        this.totalMissed = overallExpected - overallReceived;
        this.overallCoverage = overallCoverage;
        this.fixtureCoverage = fixtureCoverage;
        this.channelCoverage = channelCoverage;
        this.missedByScenario = missedByScenario;
        this.scenarioResults = scenarioResults;
        this.runAt = runAt;
    }

    public int overallExpected() {
        return overallExpected;
    }

    public int getOverallExpected() {
        return overallExpected;
    }

    public int overallReceived() {
        return overallReceived;
    }

    public int getOverallReceived() {
        return overallReceived;
    }

    public int totalMissed() {
        return totalMissed;
    }

    public int getTotalMissed() {
        return totalMissed;
    }

    public String overallCoverage() {
        return overallCoverage;
    }

    public String getOverallCoverage() {
        return overallCoverage;
    }

    public Map<String, String> fixtureCoverage() {
        return fixtureCoverage;
    }

    public Map<String, String> getFixtureCoverage() {
        return fixtureCoverage;
    }

    public Map<String, String> channelCoverage() {
        return channelCoverage;
    }

    public Map<String, String> getChannelCoverage() {
        return channelCoverage;
    }

    public Map<String, Integer> missedByScenario() {
        return missedByScenario;
    }

    public Map<String, Integer> getMissedByScenario() {
        return missedByScenario;
    }

    public List<ScenarioResult> scenarioResults() {
        return scenarioResults;
    }

    public List<ScenarioResult> getScenarioResults() {
        return scenarioResults;
    }

    public Instant runAt() {
        return runAt;
    }

    public Instant getRunAt() {
        return runAt;
    }
}

package io.errly.testharness;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class CoverageCalculator {

    private CoverageCalculator() {
    }

    public static CoverageReport calculate(List<ScenarioResult> results) {
        int expected = results.stream().mapToInt(ScenarioResult::expectedEvents).sum();
        int received = results.stream().mapToInt(ScenarioResult::receivedEvents).sum();

        Map<String, int[]> fixtureTotals = new LinkedHashMap<>();
        Map<String, int[]> channelTotals = new LinkedHashMap<>();
        Map<String, Integer> missedByScenario = new LinkedHashMap<>();

        for (ScenarioResult result : results) {
            accumulate(fixtureTotals, result.scenario().fixture(), result.expectedEvents(), result.receivedEvents());
            accumulate(channelTotals, result.scenario().channel().key(), result.expectedEvents(), result.receivedEvents());
            missedByScenario.put(result.scenario().id(), result.missedEvents());
        }

        return new CoverageReport(
                expected,
                received,
                formatCoverage(received, expected),
                formatTotals(fixtureTotals),
                formatTotals(channelTotals),
                missedByScenario,
                results);
    }

    private static void accumulate(Map<String, int[]> totals, String key, int expected, int received) {
        totals.computeIfAbsent(key, ignored -> new int[2]);
        totals.get(key)[0] += expected;
        totals.get(key)[1] += received;
    }

    private static Map<String, String> formatTotals(Map<String, int[]> totals) {
        Map<String, String> formatted = new LinkedHashMap<>();
        totals.forEach((key, value) -> formatted.put(key, formatCoverage(value[1], value[0])));
        return formatted;
    }

    private static String formatCoverage(int received, int expected) {
        if (expected == 0) {
            return "0%";
        }
        return Math.round((received * 100.0f) / expected) + "%";
    }
}

package io.errly.testharness;

public final class ScenarioResult {

    private final ScenarioDefinition scenario;
    private final int receivedEvents;
    private final String failureReason;

    public ScenarioResult(ScenarioDefinition scenario, int receivedEvents, String failureReason) {
        this.scenario = scenario;
        this.receivedEvents = receivedEvents;
        this.failureReason = failureReason;
    }

    public static ScenarioResult completed(ScenarioDefinition scenario, int receivedEvents) {
        return new ScenarioResult(scenario, receivedEvents, null);
    }

    public static ScenarioResult failed(ScenarioDefinition scenario, int receivedEvents, String failureReason) {
        return new ScenarioResult(scenario, receivedEvents, failureReason);
    }

    public ScenarioDefinition scenario() {
        return scenario;
    }

    public ScenarioDefinition getScenario() {
        return scenario;
    }

    public int receivedEvents() {
        return receivedEvents;
    }

    public int getReceivedEvents() {
        return receivedEvents;
    }

    public String failureReason() {
        return failureReason;
    }

    public String getFailureReason() {
        return failureReason;
    }

    public int expectedEvents() {
        return scenario.expectedEvents();
    }

    public int getExpectedEvents() {
        return expectedEvents();
    }

    public int missedEvents() {
        return Math.max(0, expectedEvents() - receivedEvents);
    }

    public int getMissedEvents() {
        return missedEvents();
    }
}

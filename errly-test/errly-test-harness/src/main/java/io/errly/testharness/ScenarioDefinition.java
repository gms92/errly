package io.errly.testharness;

import java.time.Duration;

public final class ScenarioDefinition {

    private final String id;
    private final String fixture;
    private final CaptureChannel channel;
    private final int expectedEvents;
    private final Duration timeout;

    public ScenarioDefinition(
            String id,
            String fixture,
            CaptureChannel channel,
            int expectedEvents,
            Duration timeout) {
        this.id = id;
        this.fixture = fixture;
        this.channel = channel;
        this.expectedEvents = expectedEvents;
        this.timeout = timeout;
    }

    public String id() {
        return id;
    }

    public String getId() {
        return id;
    }

    public String fixture() {
        return fixture;
    }

    public String getFixture() {
        return fixture;
    }

    public CaptureChannel channel() {
        return channel;
    }

    public CaptureChannel getChannel() {
        return channel;
    }

    public int expectedEvents() {
        return expectedEvents;
    }

    public int getExpectedEvents() {
        return expectedEvents;
    }

    public Duration timeout() {
        return timeout;
    }

    public Duration getTimeout() {
        return timeout;
    }

    public String marker() {
        return "scenario:" + id;
    }
}

package io.errly.testharness;

import java.time.Duration;
import java.util.List;

public final class ScenarioCatalog {

    private ScenarioCatalog() {
    }

    public static List<ScenarioDefinition> boot3Scenarios() {
        return scenariosFor("spring-boot3");
    }

    public static List<ScenarioDefinition> boot2Scenarios() {
        return scenariosFor("spring-boot2");
    }

    private static List<ScenarioDefinition> scenariosFor(String fixture) {
        return List.of(
                new ScenarioDefinition("http_mvc_unhandled", fixture, CaptureChannel.HTTP_MVC, 1, Duration.ofSeconds(3)),
                new ScenarioDefinition("manual_capture", fixture, CaptureChannel.MANUAL_CAPTURE, 1, Duration.ofSeconds(3)),
                new ScenarioDefinition("uncaught_thread", fixture, CaptureChannel.UNCAUGHT_THREAD, 1, Duration.ofSeconds(3)),
                new ScenarioDefinition("async", fixture, CaptureChannel.ASYNC, 1, Duration.ofSeconds(3)),
                new ScenarioDefinition("executor", fixture, CaptureChannel.EXECUTOR, 1, Duration.ofSeconds(3)),
                new ScenarioDefinition("scheduled", fixture, CaptureChannel.SCHEDULED, 1, Duration.ofSeconds(3)),
                new ScenarioDefinition("logger_error", fixture, CaptureChannel.LOGGER_ERROR, 1, Duration.ofSeconds(3)),
                new ScenarioDefinition("event_listener", fixture, CaptureChannel.EVENT_LISTENER, 1, Duration.ofSeconds(3)));
    }
}

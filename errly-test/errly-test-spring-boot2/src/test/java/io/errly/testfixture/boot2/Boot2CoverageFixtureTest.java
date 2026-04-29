package io.errly.testfixture.boot2;

import static org.assertj.core.api.Assertions.assertThat;

import io.errly.testharness.CaptureChannel;
import io.errly.testharness.CoverageReport;
import io.errly.testharness.FixtureRunner;
import io.errly.testharness.ScenarioCatalog;
import io.errly.testharness.ScenarioDefinition;
import io.errly.testharness.ScenarioResult;
import io.errly.testharness.TestCollectorServer;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest(
        classes = Boot2FixtureApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class Boot2CoverageFixtureTest {

    private static final TestCollectorServer COLLECTOR = TestCollectorServer.startRandomPort();

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("errly.endpoint", () -> COLLECTOR.baseUrl() + "/api/errors");
        registry.add("errly.api-key", () -> "test-key");
    }

    @LocalServerPort
    int port;

    @AfterAll
    static void closeCollector() {
        COLLECTOR.close();
    }

    @Test
    void producesCoverageReportForAllBoot2Scenarios() throws Exception {
        List<ScenarioResult> results = new ArrayList<>();
        for (ScenarioDefinition scenario : ScenarioCatalog.boot2Scenarios()) {
            COLLECTOR.reset();
            HttpResponse<String> response;
            try {
                response = trigger(scenario);
            } catch (Exception e) {
                results.add(ScenarioResult.failed(scenario, 0, "trigger failure"));
                continue;
            }
            int expectedStatus = scenario.channel() == CaptureChannel.HTTP_MVC ? 500 : 202;
            if (response.statusCode() != expectedStatus) {
                results.add(ScenarioResult.failed(scenario, 0, "trigger failure"));
                continue;
            }
            results.add(FixtureRunner.awaitScenario(scenario, () -> COLLECTOR.countByMarker(scenario.marker())));
        }

        CoverageReport report = FixtureRunner.run(results);

        assertThat(results).hasSize(8);
        assertThat(report.overallExpected()).isEqualTo(8);
        assertThat(report.fixtureCoverage()).containsKey("spring-boot2");
        assertThat(report.channelCoverage().keySet()).containsExactlyInAnyOrder(
                "http_mvc", "manual_capture", "uncaught_thread", "async", "executor", "scheduled", "logger_error", "event_listener");
        assertThat(results).allMatch(result -> result.receivedEvents() >= 1);
        assertThat(FixtureRunner.consoleReport(results)).contains("overall");
        assertThat(FixtureRunner.jsonReport(results)).contains("\"overallCoverage\"");
    }

    private HttpResponse<String> trigger(ScenarioDefinition scenario) throws Exception {
        String path;
        switch (scenario.id()) {
            case "http_mvc_unhandled":
                path = "/coverage/http-mvc";
                break;
            case "manual_capture":
                path = "/coverage/manual";
                break;
            case "uncaught_thread":
                path = "/coverage/uncaught-thread";
                break;
            case "async":
                path = "/coverage/async";
                break;
            case "executor":
                path = "/coverage/executor";
                break;
            case "scheduled":
                path = "/coverage/scheduled";
                break;
            case "logger_error":
                path = "/coverage/logger-error";
                break;
            case "event_listener":
                path = "/coverage/event-listener";
                break;
            default:
                throw new IllegalArgumentException("Unknown scenario " + scenario.id());
        }

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + path + "?marker=" + scenario.marker()))
                .GET()
                .build();
        return HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
    }
}

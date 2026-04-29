package io.errly.testharness;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;

class TestCollectorServerTest {

    @Test
    void storesEventsAndMatchesByScenarioMarker() throws Exception {
        try (TestCollectorServer collector = TestCollectorServer.startRandomPort()) {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(collector.baseUrl() + "/api/errors"))
                    .header("Content-Type", "application/json")
                    .header("X-API-Key", "test-key")
                    .POST(HttpRequest.BodyPublishers.ofString("{\"message\":\"scenario:http_mvc_unhandled\"}"))
                    .build();

            HttpResponse<String> response = HttpClient.newHttpClient()
                    .send(request, HttpResponse.BodyHandlers.ofString());

            assertThat(response.statusCode()).isEqualTo(202);
            assertThat(collector.countByMarker("scenario:http_mvc_unhandled")).isEqualTo(1);
        }
    }
}

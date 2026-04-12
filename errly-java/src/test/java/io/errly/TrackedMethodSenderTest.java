package io.errly;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class TrackedMethodSenderTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void sendsJsonPayloadWithApiKeyHeaderToConfiguredEndpoint() throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<String> body = new AtomicReference<>();
        AtomicReference<String> apiKey = new AtomicReference<>();
        AtomicReference<String> method = new AtomicReference<>();
        AtomicReference<String> contentType = new AtomicReference<>();

        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/tracked", exchange -> handle(exchange, body, apiKey, method, contentType, latch));
        server.start();

        try {
            TrackedMethodSender sender = new TrackedMethodSender(
                "http://localhost:" + server.getAddress().getPort() + "/tracked",
                "test-api-key");

            sender.sendAsync(new TrackedMethodPayload(
                "checkout",
                "io.errly.SampleService",
                "charge",
                42L,
                "success",
                Instant.parse("2026-04-11T12:00:00Z")));

            assertThat(latch.await(5, TimeUnit.SECONDS)).isTrue();

            JsonNode json = mapper.readTree(body.get());
            assertThat(method.get()).isEqualTo("POST");
            assertThat(apiKey.get()).isEqualTo("test-api-key");
            assertThat(contentType.get()).contains("application/json");
            assertThat(json.get("group").asText()).isEqualTo("checkout");
            assertThat(json.get("className").asText()).isEqualTo("io.errly.SampleService");
            assertThat(json.get("methodName").asText()).isEqualTo("charge");
            assertThat(json.get("durationMs").asLong()).isEqualTo(42L);
            assertThat(json.get("status").asText()).isEqualTo("success");
            assertThat(json.get("timestamp").asText()).isEqualTo("2026-04-11T12:00:00Z");
        } finally {
            server.stop(0);
        }
    }

    private void handle(
            HttpExchange exchange,
            AtomicReference<String> body,
            AtomicReference<String> apiKey,
            AtomicReference<String> method,
            AtomicReference<String> contentType,
            CountDownLatch latch) throws IOException {
        byte[] requestBody = exchange.getRequestBody().readAllBytes();
        body.set(new String(requestBody, StandardCharsets.UTF_8));
        apiKey.set(exchange.getRequestHeaders().getFirst("X-API-Key"));
        method.set(exchange.getRequestMethod());
        contentType.set(exchange.getRequestHeaders().getFirst("Content-Type"));
        exchange.sendResponseHeaders(200, -1);
        exchange.close();
        latch.countDown();
    }
}

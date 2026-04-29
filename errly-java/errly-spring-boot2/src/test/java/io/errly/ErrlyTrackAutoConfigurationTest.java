package io.errly;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.springframework.aop.support.AopUtils;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.aop.AopAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class ErrlyTrackAutoConfigurationTest {

    private final ObjectMapper mapper = new ObjectMapper();

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(
            ErrlyAutoConfiguration.class,
            AopAutoConfiguration.class))
        .withUserConfiguration(TestApp.class);

    @Test
    void autoConfiguredAspectInstrumentsAnnotatedBean() throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<String> body = new AtomicReference<>();
        AtomicReference<String> apiKey = new AtomicReference<>();

        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/tracked", exchange -> handle(exchange, body, apiKey, latch));
        server.start();

        try {
            runner.withPropertyValues(
                    "spring.aop.auto=true",
                    "errly.http-interception-enabled=false",
                    "errly.api-key=test-api-key",
                    "errly.tracked-method-endpoint=http://localhost:" + server.getAddress().getPort() + "/tracked")
                .run(context -> {
                    SampleTrackedService service = context.getBean(SampleTrackedService.class);
                    assertThat(AopUtils.isAopProxy(service)).isTrue();
                    assertThat(service.work()).isEqualTo("ok");
                });

            assertThat(latch.await(5, TimeUnit.SECONDS)).isTrue();

            JsonNode json = mapper.readTree(body.get());
            assertThat(apiKey.get()).isEqualTo("test-api-key");
            assertThat(json.get("group").asText()).isEqualTo("billing");
            assertThat(json.get("className").asText()).isEqualTo(SampleTrackedService.class.getName());
            assertThat(json.get("methodName").asText()).isEqualTo("work");
            assertThat(json.get("status").asText()).isEqualTo("success");
            assertThat(json.get("durationMs").asLong()).isGreaterThanOrEqualTo(0L);
            assertThat(Instant.parse(json.get("timestamp").asText())).isNotNull();
        } finally {
            server.stop(0);
        }
    }

    @org.springframework.boot.test.context.TestConfiguration(proxyBeanMethods = false)
    static class TestApp {
        @org.springframework.context.annotation.Bean
        public SampleTrackedService sampleTrackedService() {
            return new SampleTrackedService();
        }
    }

    public static class SampleTrackedService {
        @ErrlyTrack(group = "billing")
        public String work() {
            return "ok";
        }
    }

    private void handle(
            HttpExchange exchange,
            AtomicReference<String> body,
            AtomicReference<String> apiKey,
            CountDownLatch latch) throws IOException {
        byte[] requestBody = exchange.getRequestBody().readAllBytes();
        body.set(new String(requestBody, StandardCharsets.UTF_8));
        apiKey.set(exchange.getRequestHeaders().getFirst("X-API-Key"));
        exchange.sendResponseHeaders(200, -1);
        exchange.close();
        latch.countDown();
    }
}

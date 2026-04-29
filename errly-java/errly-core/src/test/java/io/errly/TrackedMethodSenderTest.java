package io.errly;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Flow;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TrackedMethodSenderTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void sendsJsonPayloadWithApiKeyHeaderToConfiguredEndpoint() throws Exception {
        HttpClient httpClient = mock(HttpClient.class);
        @SuppressWarnings("unchecked")
        HttpResponse<String> response = (HttpResponse<String>) mock(HttpResponse.class);
        when(httpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenReturn(response);

        TrackedMethodSender sender = new TrackedMethodSender(
            "http://example.test/tracked",
            "test-api-key",
            httpClient);

        sender.sendAsync(new TrackedMethodPayload(
            "checkout",
            "io.errly.SampleService",
            "charge",
            42L,
            "success",
            Instant.parse("2026-04-11T12:00:00Z")));

        ArgumentCaptor<HttpRequest> requestCaptor = ArgumentCaptor.forClass(HttpRequest.class);
        verify(httpClient, timeout(1000)).send(requestCaptor.capture(), any(HttpResponse.BodyHandler.class));

        HttpRequest request = requestCaptor.getValue();
        assertThat(request.method()).isEqualTo("POST");
        assertThat(request.uri()).isEqualTo(URI.create("http://example.test/tracked"));
        assertThat(request.headers().firstValue("X-API-Key")).contains("test-api-key");
        assertThat(request.headers().firstValue("Content-Type")).contains("application/json");

        String json = readBody(request);
        JsonNode node = mapper.readTree(json);
        assertThat(node.get("group").asText()).isEqualTo("checkout");
        assertThat(node.get("className").asText()).isEqualTo("io.errly.SampleService");
        assertThat(node.get("methodName").asText()).isEqualTo("charge");
        assertThat(node.get("durationMs").asLong()).isEqualTo(42L);
        assertThat(node.get("status").asText()).isEqualTo("success");
        assertThat(node.get("timestamp").asText()).isEqualTo("2026-04-11T12:00:00Z");
    }

    private static String readBody(HttpRequest request) {
        return request.bodyPublisher()
            .map(publisher -> {
                BodySubscriber subscriber = new BodySubscriber();
                publisher.subscribe(subscriber);
                return subscriber.body();
            })
            .orElse("");
    }

    private static final class BodySubscriber implements Flow.Subscriber<ByteBuffer> {
        private final List<ByteBuffer> chunks = new ArrayList<>();
        private final CountDownLatch done = new CountDownLatch(1);

        @Override
        public void onSubscribe(Flow.Subscription subscription) {
            subscription.request(Long.MAX_VALUE);
        }

        @Override
        public void onNext(ByteBuffer item) {
            chunks.add(item);
        }

        @Override
        public void onError(Throwable throwable) {
            done.countDown();
        }

        @Override
        public void onComplete() {
            done.countDown();
        }

        private String body() {
            try {
                done.await(1, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            int size = chunks.stream().mapToInt(ByteBuffer::remaining).sum();
            byte[] bytes = new byte[size];
            int offset = 0;
            for (ByteBuffer chunk : chunks) {
                ByteBuffer copy = chunk.duplicate();
                int length = copy.remaining();
                copy.get(bytes, offset, length);
                offset += length;
            }
            return new String(bytes, StandardCharsets.UTF_8);
        }
    }
}

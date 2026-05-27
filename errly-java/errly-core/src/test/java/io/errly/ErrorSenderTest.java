package io.errly;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Flow;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ErrorSenderTest {

    @Test
    @SuppressWarnings("unchecked")
    void sendsPayloadAsynchronously() throws Exception {
        HttpClient httpClient = mock(HttpClient.class);
        @SuppressWarnings("rawtypes")
        HttpResponse response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(200);
        when(httpClient.send(any(HttpRequest.class), any())).thenReturn(response);

        CountDownLatch latch = new CountDownLatch(1);
        ErrorSender sender = new ErrorSender("http://localhost/errors", "key-123", httpClient, latch::countDown);

        ErrorPayload payload = ErrorPayload.from(new RuntimeException("test"));
        sender.sendAsync(payload);

        boolean completed = latch.await(2, TimeUnit.SECONDS);
        assertThat(completed).isTrue();
        verify(httpClient).send(any(HttpRequest.class), any());
    }

    @Test
    @SuppressWarnings("unchecked")
    void sendsApiKeyHeader() throws Exception {
        HttpClient httpClient = mock(HttpClient.class);
        @SuppressWarnings("rawtypes")
        HttpResponse response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(200);
        when(httpClient.send(any(HttpRequest.class), any())).thenReturn(response);

        CountDownLatch latch = new CountDownLatch(1);
        ErrorSender sender = new ErrorSender("http://localhost/errors", "my-api-key", httpClient, latch::countDown);

        sender.sendAsync(ErrorPayload.from(new RuntimeException("test")));
        latch.await(2, TimeUnit.SECONDS);

        ArgumentCaptor<HttpRequest> captor = ArgumentCaptor.forClass(HttpRequest.class);
        verify(httpClient).send(captor.capture(), any());
        assertThat(captor.getValue().headers().firstValue("X-API-Key")).hasValue("my-api-key");
    }

    @Test
    @SuppressWarnings("unchecked")
    void sendAsyncThrowableUsesConfiguredSourceCodePackages() throws Exception {
        HttpClient httpClient = mock(HttpClient.class);
        @SuppressWarnings("rawtypes")
        HttpResponse response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(200);
        when(httpClient.send(any(HttpRequest.class), any())).thenReturn(response);

        CountDownLatch latch = new CountDownLatch(1);
        ErrorSender sender = new ErrorSender(
            "http://localhost/errors",
            "my-api-key",
            java.util.List.of("com.myapp"),
            httpClient,
            latch::countDown
        );

        RuntimeException ex = new RuntimeException("invalid json");
        ex.setStackTrace(new StackTraceElement[] {
            frame("com.fasterxml.jackson.core.JsonParser", "_constructError", "JsonParser.java", 2477),
            frame("com.myapp.partner.PartnerClient", "fetchOrder", "PartnerClient.java", 30)
        });

        sender.sendAsync(ex);
        boolean completed = latch.await(2, TimeUnit.SECONDS);

        assertThat(completed).isTrue();
        ArgumentCaptor<HttpRequest> captor = ArgumentCaptor.forClass(HttpRequest.class);
        verify(httpClient).send(captor.capture(), any());
        String json = bodyAsString(captor.getValue());
        assertThat(json).contains("\"topClass\":\"com.myapp.partner.PartnerClient\"");
        assertThat(json).contains("\"topMethod\":\"fetchOrder\"");
        assertThat(json).contains("\"topLine\":30");
    }

    private static StackTraceElement frame(String className, String methodName, String fileName, int lineNumber) {
        return new StackTraceElement(className, methodName, fileName, lineNumber);
    }

    private static String bodyAsString(HttpRequest request) throws InterruptedException {
        HttpRequest.BodyPublisher publisher = request.bodyPublisher().orElseThrow();
        StringBuilder body = new StringBuilder();
        CountDownLatch latch = new CountDownLatch(1);

        publisher.subscribe(new Flow.Subscriber<>() {
            @Override
            public void onSubscribe(Flow.Subscription subscription) {
                subscription.request(Long.MAX_VALUE);
            }

            @Override
            public void onNext(ByteBuffer item) {
                body.append(StandardCharsets.UTF_8.decode(item.duplicate()));
            }

            @Override
            public void onError(Throwable throwable) {
                latch.countDown();
            }

            @Override
            public void onComplete() {
                latch.countDown();
            }
        });

        assertThat(latch.await(2, TimeUnit.SECONDS)).isTrue();
        return body.toString();
    }
}

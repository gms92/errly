package io.errortracker;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.concurrent.CountDownLatch;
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
}

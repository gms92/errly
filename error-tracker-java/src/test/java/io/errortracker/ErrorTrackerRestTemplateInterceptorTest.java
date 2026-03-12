package io.errortracker;

import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.URI;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ErrorTrackerRestTemplateInterceptorTest {

    private final ErrorTrackerRestTemplateInterceptor interceptor = new ErrorTrackerRestTemplateInterceptor();

    @Test
    void wrapsIOExceptionWithUrlAndMethod() throws Exception {
        HttpRequest request = mockRequest("GET", "https://api.example.com/users");
        ClientHttpRequestExecution execution = mock(ClientHttpRequestExecution.class);
        when(execution.execute(any(), any())).thenThrow(new IOException("connection refused"));

        assertThatThrownBy(() -> interceptor.intercept(request, new byte[0], execution))
            .isInstanceOf(OutboundHttpException.class)
            .hasMessageContaining("GET")
            .hasMessageContaining("https://api.example.com/users")
            .hasCauseInstanceOf(IOException.class);
    }

    @Test
    void wrapsHttpStatusCodeExceptionWithStatusCode() throws Exception {
        HttpRequest request = mockRequest("POST", "https://api.example.com/charge");
        ClientHttpRequestExecution execution = mock(ClientHttpRequestExecution.class);
        when(execution.execute(any(), any())).thenThrow(
            HttpClientErrorException.create(HttpStatus.NOT_FOUND, "Not Found", null, null, null));

        assertThatThrownBy(() -> interceptor.intercept(request, new byte[0], execution))
            .isInstanceOf(OutboundHttpException.class)
            .satisfies(ex -> assertThat(((OutboundHttpException) ex).getStatusCode()).isEqualTo(404));
    }

    @Test
    void doesNotWrapSuccessfulResponse() throws Exception {
        HttpRequest request = mockRequest("GET", "https://api.example.com/ok");
        ClientHttpRequestExecution execution = mock(ClientHttpRequestExecution.class);
        ClientHttpResponse response = mock(ClientHttpResponse.class);
        when(execution.execute(any(), any())).thenReturn(response);

        ClientHttpResponse result = interceptor.intercept(request, new byte[0], execution);
        assertThat(result).isSameAs(response);
    }

    private HttpRequest mockRequest(String method, String url) {
        HttpRequest request = mock(HttpRequest.class);
        when(request.getMethod()).thenReturn(HttpMethod.valueOf(method));
        when(request.getURI()).thenReturn(URI.create(url));
        return request;
    }

    @Nested
    class IntegrationTest {

        @RegisterExtension
        static WireMockExtension wm = WireMockExtension.newInstance()
            .options(wireMockConfig().dynamicPort())
            .build();

        @Test
        void capturesRealHttpErrorFromWireMock() {
            wm.stubFor(get("/fail").willReturn(aResponse().withStatus(503)));

            RestTemplate restTemplate = new RestTemplateBuilder()
                .additionalInterceptors(new ErrorTrackerRestTemplateInterceptor())
                .build();
            restTemplate.setErrorHandler(new ErrorTrackerResponseErrorHandler());

            assertThatThrownBy(() -> restTemplate.getForObject(wm.baseUrl() + "/fail", String.class))
                .isInstanceOf(OutboundHttpException.class)
                .satisfies(ex -> {
                    OutboundHttpException ohe = (OutboundHttpException) ex;
                    assertThat(ohe.getStatusCode()).isEqualTo(503);
                    assertThat(ohe.getHttpMethod()).isEqualTo("GET");
                    assertThat(ohe.getUrl()).contains("/fail");
                });
        }

        @Test
        void capturesNetworkErrorWhenServerIsDown() throws Exception {
            int freePort;
            try (ServerSocket s = new ServerSocket(0)) {
                freePort = s.getLocalPort();
            }

            RestTemplate restTemplate = new RestTemplateBuilder()
                .additionalInterceptors(new ErrorTrackerRestTemplateInterceptor())
                .build();

            final int port = freePort;
            assertThatThrownBy(() -> restTemplate.getForObject("http://localhost:" + port + "/test", String.class))
                .isInstanceOf(OutboundHttpException.class)
                .satisfies(ex -> assertThat(((OutboundHttpException) ex).getStatusCode()).isNull());
        }
    }
}

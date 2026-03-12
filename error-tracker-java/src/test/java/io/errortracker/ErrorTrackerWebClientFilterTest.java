package io.errortracker;

import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.test.StepVerifier;

import java.net.ServerSocket;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;

class ErrorTrackerWebClientFilterTest {

    @RegisterExtension
    static WireMockExtension wm = WireMockExtension.newInstance()
        .options(wireMockConfig().dynamicPort())
        .build();

    @Test
    void wrapsHttpErrorWithUrlAndStatusCode() {
        wm.stubFor(get("/fail").willReturn(aResponse().withStatus(503)));

        WebClient client = WebClient.builder()
            .filter(new ErrorTrackerWebClientFilter())
            .build();

        StepVerifier.create(
            client.get()
                .uri(wm.baseUrl() + "/fail")
                .retrieve()
                .bodyToMono(String.class)
        )
        .expectErrorSatisfies(ex -> {
            assertThat(ex).isInstanceOf(OutboundHttpException.class);
            OutboundHttpException ohe = (OutboundHttpException) ex;
            assertThat(ohe.getStatusCode()).isEqualTo(503);
            assertThat(ohe.getHttpMethod()).isEqualTo("GET");
            assertThat(ohe.getUrl()).contains("/fail");
        })
        .verify();
    }

    @Test
    void wrapsNetworkErrorWithNullStatusCode() throws Exception {
        int freePort;
        try (ServerSocket s = new ServerSocket(0)) {
            freePort = s.getLocalPort();
        }

        WebClient client = WebClient.builder()
            .filter(new ErrorTrackerWebClientFilter())
            .build();

        final int port = freePort;
        StepVerifier.create(
            client.get()
                .uri("http://localhost:" + port + "/test")
                .retrieve()
                .bodyToMono(String.class)
        )
        .expectErrorSatisfies(ex -> {
            assertThat(ex).isInstanceOf(OutboundHttpException.class);
            assertThat(((OutboundHttpException) ex).getStatusCode()).isNull();
        })
        .verify();
    }
}

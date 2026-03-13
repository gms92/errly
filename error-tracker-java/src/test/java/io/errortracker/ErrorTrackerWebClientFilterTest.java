package io.errortracker;

import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ExchangeFunction;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;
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

    private ErrorTrackerProperties propsEnabled() {
        ErrorTrackerProperties p = new ErrorTrackerProperties();
        p.setCaptureOutboundHttpBody(true);
        p.setMaskFields(java.util.List.of());
        p.setBodyMaxChars(2048);
        return p;
    }

    private ErrorTrackerProperties propsDisabled() { return new ErrorTrackerProperties(); }

    @Test
    void wrapsHttpErrorWithUrlAndStatusCode() {
        wm.stubFor(get("/fail").willReturn(aResponse().withStatus(503)));

        ErrorTrackerProperties props = propsDisabled();
        WebClient client = WebClient.builder()
            .filter(new ErrorTrackerWebClientFilter(props, new BodyMasker(props)))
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

        ErrorTrackerProperties props = propsDisabled();
        WebClient client = WebClient.builder()
            .filter(new ErrorTrackerWebClientFilter(props, new BodyMasker(props)))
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

    @Test
    void capturesBodyFromRequestAttributeWhenEnabled() {
        ErrorTrackerProperties props = propsEnabled();
        ErrorTrackerWebClientFilter filter = new ErrorTrackerWebClientFilter(props, new BodyMasker(props));

        ClientRequest request = ClientRequest.create(org.springframework.http.HttpMethod.POST,
                java.net.URI.create("https://api.x.com/pay"))
            .attribute("error-tracker.request-body", "{\"amount\":99}")
            .header("Content-Type", "application/json")
            .build();

        ExchangeFunction exchange = r -> Mono.error(new java.io.IOException("network fail"));

        reactor.test.StepVerifier.create(filter.filter(request, exchange))
            .expectErrorSatisfies(ex -> {
                assertThat(ex).isInstanceOf(OutboundHttpException.class);
                assertThat(((OutboundHttpException) ex).getOutboundBody()).isEqualTo("{\"amount\":99}");
            })
            .verify();
    }

    @Test
    void bodyIsNullWhenAttributeAbsent() {
        ErrorTrackerProperties props = propsEnabled();
        ErrorTrackerWebClientFilter filter = new ErrorTrackerWebClientFilter(props, new BodyMasker(props));

        ClientRequest request = ClientRequest.create(org.springframework.http.HttpMethod.POST,
                java.net.URI.create("https://api.x.com/pay"))
            .build();

        ExchangeFunction exchange = r -> Mono.error(new java.io.IOException("fail"));

        reactor.test.StepVerifier.create(filter.filter(request, exchange))
            .expectErrorSatisfies(ex -> {
                assertThat(ex).isInstanceOf(OutboundHttpException.class);
                assertThat(((OutboundHttpException) ex).getOutboundBody()).isNull();
            })
            .verify();
    }

    @Test
    void bodyIsNullWhenDisabled() {
        ErrorTrackerWebClientFilter filter =
            new ErrorTrackerWebClientFilter(propsDisabled(), new BodyMasker(propsDisabled()));

        ClientRequest request = ClientRequest.create(org.springframework.http.HttpMethod.POST,
                java.net.URI.create("https://api.x.com/pay"))
            .attribute("error-tracker.request-body", "{\"amount\":99}")
            .build();

        ExchangeFunction exchange = r -> Mono.error(new java.io.IOException("fail"));

        reactor.test.StepVerifier.create(filter.filter(request, exchange))
            .expectErrorSatisfies(ex ->
                assertThat(((OutboundHttpException) ex).getOutboundBody()).isNull()
            )
            .verify();
    }
}

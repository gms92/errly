package io.errly;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.ExchangeFunction;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;
import static org.assertj.core.api.Assertions.assertThat;

class ErrlyWebClientFilterTest {

    private ErrlyProperties propsEnabled() {
        ErrlyProperties p = new ErrlyProperties();
        p.setCaptureOutboundHttpBody(true);
        p.setMaskFields(java.util.List.of());
        p.setBodyMaxChars(2048);
        return p;
    }

    private ErrlyProperties propsDisabled() { return new ErrlyProperties(); }

    @Test
    void wrapsHttpErrorWithUrlAndStatusCode() {
        ErrlyProperties props = propsDisabled();
        ErrlyWebClientFilter filter = new ErrlyWebClientFilter(props, new BodyMasker(props));
        ClientRequest request = ClientRequest.create(org.springframework.http.HttpMethod.GET,
                java.net.URI.create("http://localhost/fail"))
            .build();
        ExchangeFunction exchange = r -> Mono.just(
            ClientResponse.create(HttpStatus.SERVICE_UNAVAILABLE).build()
        );

        StepVerifier.create(
            filter.filter(request, exchange)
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
    void wrapsNetworkErrorWithNullStatusCode() {
        ErrlyProperties props = propsDisabled();
        ErrlyWebClientFilter filter = new ErrlyWebClientFilter(props, new BodyMasker(props));
        ClientRequest request = ClientRequest.create(org.springframework.http.HttpMethod.GET,
                java.net.URI.create("http://localhost/test"))
            .build();
        ExchangeFunction exchange = r -> Mono.error(new java.io.IOException("connection refused"));

        StepVerifier.create(
            filter.filter(request, exchange)
        )
        .expectErrorSatisfies(ex -> {
            assertThat(ex).isInstanceOf(OutboundHttpException.class);
            assertThat(((OutboundHttpException) ex).getStatusCode()).isNull();
        })
        .verify();
    }

    @Test
    void capturesBodyFromRequestAttributeWhenEnabled() {
        ErrlyProperties props = propsEnabled();
        ErrlyWebClientFilter filter = new ErrlyWebClientFilter(props, new BodyMasker(props));

        ClientRequest request = ClientRequest.create(org.springframework.http.HttpMethod.POST,
                java.net.URI.create("https://api.x.com/pay"))
            .attribute("errly.request-body", "{\"amount\":99}")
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
        ErrlyProperties props = propsEnabled();
        ErrlyWebClientFilter filter = new ErrlyWebClientFilter(props, new BodyMasker(props));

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
        ErrlyWebClientFilter filter =
            new ErrlyWebClientFilter(propsDisabled(), new BodyMasker(propsDisabled()));

        ClientRequest request = ClientRequest.create(org.springframework.http.HttpMethod.POST,
                java.net.URI.create("https://api.x.com/pay"))
            .attribute("errly.request-body", "{\"amount\":99}")
            .build();

        ExchangeFunction exchange = r -> Mono.error(new java.io.IOException("fail"));

        reactor.test.StepVerifier.create(filter.filter(request, exchange))
            .expectErrorSatisfies(ex ->
                assertThat(((OutboundHttpException) ex).getOutboundBody()).isNull()
            )
            .verify();
    }
}

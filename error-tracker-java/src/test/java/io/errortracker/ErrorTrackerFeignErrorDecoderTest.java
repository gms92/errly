package io.errortracker;

import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import feign.Feign;
import feign.RequestLine;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.Collection;
import java.util.Map;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ErrorTrackerFeignErrorDecoderTest {

    private ErrorTrackerProperties propsEnabled() {
        ErrorTrackerProperties p = new ErrorTrackerProperties();
        p.setCaptureOutboundHttpBody(true);
        p.setMaskFields(java.util.List.of());
        p.setBodyMaxChars(2048);
        return p;
    }

    @Test
    void decodeWrapsResponseInOutboundHttpException() {
        ErrorTrackerFeignErrorDecoder decoder = new ErrorTrackerFeignErrorDecoder(
            new ErrorTrackerProperties(), new BodyMasker(new ErrorTrackerProperties()));

        feign.Response response = feign.Response.builder()
            .status(503)
            .reason("Service Unavailable")
            .request(feign.Request.create(
                feign.Request.HttpMethod.POST,
                "https://api.payment.io/v1/charges",
                Map.of(),
                null,
                null,
                null
            ))
            .headers(Map.<String, Collection<String>>of())
            .build();

        Exception result = decoder.decode("SomeClient#someMethod()", response);

        assertThat(result).isInstanceOf(OutboundHttpException.class);
        OutboundHttpException ohe = (OutboundHttpException) result;
        assertThat(ohe.getStatusCode()).isEqualTo(503);
        assertThat(ohe.getHttpMethod()).isEqualTo("POST");
        assertThat(ohe.getUrl()).isEqualTo("https://api.payment.io/v1/charges");
    }

    @Test
    void capturesBodyFromFeignRequestWhenEnabled() {
        ErrorTrackerProperties props = propsEnabled();
        ErrorTrackerFeignErrorDecoder decoder = new ErrorTrackerFeignErrorDecoder(props, new BodyMasker(props));

        feign.Request feignRequest = feign.Request.create(
            feign.Request.HttpMethod.POST,
            "https://api.x.com/pay",
            java.util.Map.of("Content-Type", java.util.List.of("application/json")),
            "{\"amount\":10}".getBytes(),
            java.nio.charset.StandardCharsets.UTF_8,
            null
        );
        feign.Response response = feign.Response.builder()
            .status(422)
            .request(feignRequest)
            .headers(java.util.Map.of())
            .build();

        Exception result = decoder.decode("SomeClient#pay()", response);

        assertThat(result).isInstanceOf(OutboundHttpException.class);
        assertThat(((OutboundHttpException) result).getOutboundBody()).isEqualTo("{\"amount\":10}");
    }

    @Test
    void bodyIsNullWhenRequestHasNoBody() {
        ErrorTrackerProperties props = propsEnabled();
        ErrorTrackerFeignErrorDecoder decoder = new ErrorTrackerFeignErrorDecoder(props, new BodyMasker(props));

        feign.Request feignRequest = feign.Request.create(
            feign.Request.HttpMethod.GET,
            "https://api.x.com/items",
            java.util.Map.of(),
            null, // no body
            null,
            null
        );
        feign.Response response = feign.Response.builder()
            .status(404)
            .request(feignRequest)
            .headers(java.util.Map.of())
            .build();

        Exception result = decoder.decode("SomeClient#get()", response);

        assertThat(result).isInstanceOf(OutboundHttpException.class);
        assertThat(((OutboundHttpException) result).getOutboundBody()).isNull();
    }

    @Test
    void bodyIsNullWhenDisabled() {
        ErrorTrackerFeignErrorDecoder decoder =
            new ErrorTrackerFeignErrorDecoder(new ErrorTrackerProperties(), new BodyMasker(new ErrorTrackerProperties()));

        feign.Request feignRequest = feign.Request.create(
            feign.Request.HttpMethod.POST,
            "https://api.x.com/pay",
            java.util.Map.of("Content-Type", java.util.List.of("application/json")),
            "{\"amount\":10}".getBytes(),
            java.nio.charset.StandardCharsets.UTF_8,
            null
        );
        feign.Response response = feign.Response.builder()
            .status(500)
            .request(feignRequest)
            .headers(java.util.Map.of())
            .build();

        Exception result = decoder.decode("SomeClient#pay()", response);
        assertThat(((OutboundHttpException) result).getOutboundBody()).isNull();
    }

    @Nested
    class IntegrationTest {

        @RegisterExtension
        static WireMockExtension wm = WireMockExtension.newInstance()
            .options(wireMockConfig().dynamicPort())
            .build();

        interface TestClient {
            @RequestLine("GET /resource")
            String getResource();
        }

        @Test
        void feignClientThrowsOutboundHttpExceptionOn4xx() {
            wm.stubFor(get("/resource").willReturn(aResponse().withStatus(404)));

            TestClient client = Feign.builder()
                .errorDecoder(new ErrorTrackerFeignErrorDecoder(
                    new ErrorTrackerProperties(), new BodyMasker(new ErrorTrackerProperties())))
                .target(TestClient.class, wm.baseUrl());

            assertThatThrownBy(client::getResource)
                .isInstanceOf(OutboundHttpException.class)
                .satisfies(ex -> {
                    OutboundHttpException ohe = (OutboundHttpException) ex;
                    assertThat(ohe.getStatusCode()).isEqualTo(404);
                    assertThat(ohe.getHttpMethod()).isEqualTo("GET");
                });
        }
    }
}

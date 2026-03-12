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

    @Test
    void decodeWrapsResponseInOutboundHttpException() {
        ErrorTrackerFeignErrorDecoder decoder = new ErrorTrackerFeignErrorDecoder();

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
                .errorDecoder(new ErrorTrackerFeignErrorDecoder())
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

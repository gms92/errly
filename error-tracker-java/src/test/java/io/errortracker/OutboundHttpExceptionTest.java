package io.errortracker;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class OutboundHttpExceptionTest {

    @Test
    void storesUrlMethodAndNullStatusForNetworkError() {
        RuntimeException cause = new RuntimeException("connection refused");
        OutboundHttpException ex = new OutboundHttpException("GET", "https://api.example.com/users", null, cause);

        assertThat(ex.getUrl()).isEqualTo("https://api.example.com/users");
        assertThat(ex.getHttpMethod()).isEqualTo("GET");
        assertThat(ex.getStatusCode()).isNull();
        assertThat(ex.getCause()).isSameAs(cause);
    }

    @Test
    void storesStatusCodeForHttpError() {
        RuntimeException cause = new RuntimeException("503");
        OutboundHttpException ex = new OutboundHttpException("POST", "https://api.example.com/charge", 503, cause);

        assertThat(ex.getStatusCode()).isEqualTo(503);
    }

    @Test
    void messageContainsMethodAndUrl() {
        OutboundHttpException ex = new OutboundHttpException("POST", "https://api.payment.io/v1/charges", 402, new RuntimeException("fail"));

        assertThat(ex.getMessage()).contains("POST").contains("https://api.payment.io/v1/charges");
    }

    @Test
    void storesOutboundBodyWhenProvided() {
        OutboundHttpException ex = new OutboundHttpException("POST", "https://api.x.com/pay", 422, null, "{\"amount\":100}");
        assertThat(ex.getOutboundBody()).isEqualTo("{\"amount\":100}");
    }

    @Test
    void outboundBodyIsNullWhenFourArgConstructorUsed() {
        OutboundHttpException ex = new OutboundHttpException("GET", "https://api.x.com", 404, null);
        assertThat(ex.getOutboundBody()).isNull();
    }
}

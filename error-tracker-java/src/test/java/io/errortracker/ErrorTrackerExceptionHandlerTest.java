package io.errortracker;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ErrorTrackerExceptionHandlerTest {

    @Test
    void capturesExceptionAndSends() {
        ErrorSender sender = mock(ErrorSender.class);
        ErrorTrackerExceptionHandler handler = new ErrorTrackerExceptionHandler(sender, mock(BodyMasker.class), mock(ErrorTrackerProperties.class));

        RuntimeException ex = new RuntimeException("boom");
        assertThatThrownBy(() -> handler.handle(ex, null))
            .isInstanceOf(RuntimeException.class);

        ArgumentCaptor<ErrorPayload> captor = ArgumentCaptor.forClass(ErrorPayload.class);
        verify(sender).sendAsync(captor.capture());
        assertThat(captor.getValue().getMessage()).isEqualTo("boom");
        assertThat(captor.getValue().getExceptionClass()).isEqualTo("java.lang.RuntimeException");
    }

    @Test
    void setsInboundAndOutboundContextForOutboundHttpException() {
        ErrorSender sender = mock(ErrorSender.class);
        ErrorTrackerExceptionHandler handler = new ErrorTrackerExceptionHandler(sender, mock(BodyMasker.class), mock(ErrorTrackerProperties.class));

        OutboundHttpException ex = new OutboundHttpException("GET", "https://api.example.com/users", 404, new RuntimeException("not found"));
        jakarta.servlet.http.HttpServletRequest inboundRequest = mock(jakarta.servlet.http.HttpServletRequest.class);
        when(inboundRequest.getRequestURI()).thenReturn("/simulate/http-not-found");
        when(inboundRequest.getMethod()).thenReturn("GET");

        assertThatThrownBy(() -> handler.handle(ex, inboundRequest))
            .isInstanceOf(RuntimeException.class);

        ArgumentCaptor<ErrorPayload> captor = ArgumentCaptor.forClass(ErrorPayload.class);
        verify(sender).sendAsync(captor.capture());
        RequestContext ctx = captor.getValue().getRequest();
        assertThat(ctx).isNotNull();
        assertThat(ctx.getEndpoint()).isEqualTo("/simulate/http-not-found");
        assertThat(ctx.getHttpMethod()).isEqualTo("GET");
        assertThat(ctx.getOutboundUrl()).isEqualTo("https://api.example.com/users");
        assertThat(ctx.getOutboundMethod()).isEqualTo("GET");
        assertThat(ctx.getOutboundStatusCode()).isEqualTo(404);
    }

    @Test
    void setsRequestContextWhenRequestIsPresent() throws Exception {
        ErrorSender sender = mock(ErrorSender.class);
        ErrorTrackerExceptionHandler handler = new ErrorTrackerExceptionHandler(sender, mock(BodyMasker.class), mock(ErrorTrackerProperties.class));

        jakarta.servlet.http.HttpServletRequest request = mock(jakarta.servlet.http.HttpServletRequest.class);
        when(request.getRequestURI()).thenReturn("/api/users");
        when(request.getMethod()).thenReturn("GET");

        RuntimeException ex = new RuntimeException("with request");
        assertThatThrownBy(() -> handler.handle(ex, request))
            .isInstanceOf(RuntimeException.class);

        ArgumentCaptor<ErrorPayload> captor = ArgumentCaptor.forClass(ErrorPayload.class);
        verify(sender).sendAsync(captor.capture());
        assertThat(captor.getValue().getRequest()).isNotNull();
        assertThat(captor.getValue().getRequest().getEndpoint()).isEqualTo("/api/users");
        assertThat(captor.getValue().getRequest().getHttpMethod()).isEqualTo("GET");
    }

    @Test
    void transfersOutboundBodyFromOutboundHttpException() {
        ErrorSender sender = mock(ErrorSender.class);
        ErrorTrackerProperties props = mock(ErrorTrackerProperties.class);
        ErrorTrackerExceptionHandler handler = new ErrorTrackerExceptionHandler(sender, mock(BodyMasker.class), props);

        OutboundHttpException ex = new OutboundHttpException("POST", "https://api.x.com/pay", 422, null, "{\"amount\":100}");
        jakarta.servlet.http.HttpServletRequest request = mock(jakarta.servlet.http.HttpServletRequest.class);
        when(request.getRequestURI()).thenReturn("/checkout");
        when(request.getMethod()).thenReturn("POST");

        assertThatThrownBy(() -> handler.handle(ex, request)).isInstanceOf(RuntimeException.class);

        ArgumentCaptor<ErrorPayload> captor = ArgumentCaptor.forClass(ErrorPayload.class);
        verify(sender).sendAsync(captor.capture());
        assertThat(captor.getValue().getRequest().getOutboundBody()).isEqualTo("{\"amount\":100}");
    }

    @Test
    void capturesInboundBodyFromContentCachingWrapper() throws Exception {
        ErrorSender sender = mock(ErrorSender.class);
        BodyMasker masker = mock(BodyMasker.class);
        ErrorTrackerProperties props = mock(ErrorTrackerProperties.class);
        when(props.isCaptureInboundHttpBody()).thenReturn(true);
        when(masker.mask(any(), any())).thenReturn("{\"masked\":true}");

        ErrorTrackerExceptionHandler handler = new ErrorTrackerExceptionHandler(sender, masker, props);

        org.springframework.mock.web.MockHttpServletRequest mockReq = new org.springframework.mock.web.MockHttpServletRequest();
        mockReq.setContent("{\"user\":\"alice\"}".getBytes());
        mockReq.setContentType("application/json");
        org.springframework.web.util.ContentCachingRequestWrapper wrapper =
            new org.springframework.web.util.ContentCachingRequestWrapper(mockReq);
        // trigger caching by reading
        wrapper.getInputStream().readAllBytes();

        assertThatThrownBy(() -> handler.handle(new RuntimeException("test"), wrapper))
            .isInstanceOf(RuntimeException.class);

        ArgumentCaptor<ErrorPayload> captor = ArgumentCaptor.forClass(ErrorPayload.class);
        verify(sender).sendAsync(captor.capture());
        assertThat(captor.getValue().getRequest().getInboundBody()).isEqualTo("{\"masked\":true}");
    }
}

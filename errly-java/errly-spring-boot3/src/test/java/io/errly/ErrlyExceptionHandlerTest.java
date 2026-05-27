package io.errly;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ErrlyExceptionHandlerTest {

    private static ErrlyProperties enabledProps() {
        ErrlyProperties props = mock(ErrlyProperties.class);
        when(props.isEnabled()).thenReturn(true);
        return props;
    }

    @Test
    void doesNotSendWhenDisabled() {
        ErrorSender sender = mock(ErrorSender.class);
        ErrlyProperties props = mock(ErrlyProperties.class);
        when(props.isEnabled()).thenReturn(false);
        ErrlyExceptionHandler handler = new ErrlyExceptionHandler(sender, mock(BodyMasker.class), props);

        RuntimeException ex = new RuntimeException("should not be sent");
        assertThatThrownBy(() -> handler.handle(ex, null))
            .isInstanceOf(RuntimeException.class);

        verify(sender, never()).sendAsync(any(ErrorPayload.class));
    }

    @Test
    void capturesExceptionAndSends() {
        ErrorSender sender = mock(ErrorSender.class);
        ErrlyExceptionHandler handler = new ErrlyExceptionHandler(sender, mock(BodyMasker.class), enabledProps());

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
        ErrlyExceptionHandler handler = new ErrlyExceptionHandler(sender, mock(BodyMasker.class), enabledProps());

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
        ErrlyExceptionHandler handler = new ErrlyExceptionHandler(sender, mock(BodyMasker.class), enabledProps());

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
        ErrlyProperties props = enabledProps();
        ErrlyExceptionHandler handler = new ErrlyExceptionHandler(sender, mock(BodyMasker.class), props);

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
        ErrlyProperties props = enabledProps();
        when(props.isCaptureInboundHttpBody()).thenReturn(true);
        when(masker.mask(any(), any())).thenReturn("{\"masked\":true}");

        ErrlyExceptionHandler handler = new ErrlyExceptionHandler(sender, masker, props);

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

    @Test
    void prefersConfiguredSourceCodeFrameWhenSendingPayload() {
        ErrorSender sender = mock(ErrorSender.class);
        ErrlyProperties props = enabledProps();
        when(props.getSourceCodePackages()).thenReturn(List.of("com.myapp"));

        ErrlyExceptionHandler handler = new ErrlyExceptionHandler(sender, mock(BodyMasker.class), props);
        RuntimeException ex = new RuntimeException("boom");
        ex.setStackTrace(new StackTraceElement[] {
            frame("com.fasterxml.jackson.core.JsonParser", "_constructError", "JsonParser.java", 2477),
            frame("com.myapp.partner.PartnerClient", "fetchOrder", "PartnerClient.java", 30)
        });

        assertThatThrownBy(() -> handler.handle(ex, null)).isInstanceOf(RuntimeException.class);

        ArgumentCaptor<ErrorPayload> captor = ArgumentCaptor.forClass(ErrorPayload.class);
        verify(sender).sendAsync(captor.capture());
        assertThat(captor.getValue().getTopClass()).isEqualTo("com.myapp.partner.PartnerClient");
        assertThat(captor.getValue().getTopMethod()).isEqualTo("fetchOrder");
        assertThat(captor.getValue().getTopLine()).isEqualTo(30);
    }

    private static StackTraceElement frame(String className, String methodName, String fileName, int lineNumber) {
        return new StackTraceElement(className, methodName, fileName, lineNumber);
    }
}

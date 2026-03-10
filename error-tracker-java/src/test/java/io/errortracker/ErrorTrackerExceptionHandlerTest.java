package io.errortracker;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class ErrorTrackerExceptionHandlerTest {

    @Test
    void capturesExceptionAndSends() {
        ErrorSender sender = mock(ErrorSender.class);
        ErrorTrackerExceptionHandler handler = new ErrorTrackerExceptionHandler(sender);

        RuntimeException ex = new RuntimeException("boom");
        assertThatThrownBy(() -> handler.handle(ex, null))
            .isInstanceOf(RuntimeException.class);

        ArgumentCaptor<ErrorPayload> captor = ArgumentCaptor.forClass(ErrorPayload.class);
        verify(sender).sendAsync(captor.capture());
        assertThat(captor.getValue().getMessage()).isEqualTo("boom");
        assertThat(captor.getValue().getExceptionClass()).isEqualTo("java.lang.RuntimeException");
    }

    @Test
    void setsRequestContextWhenRequestIsPresent() throws Exception {
        ErrorSender sender = mock(ErrorSender.class);
        ErrorTrackerExceptionHandler handler = new ErrorTrackerExceptionHandler(sender);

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
}

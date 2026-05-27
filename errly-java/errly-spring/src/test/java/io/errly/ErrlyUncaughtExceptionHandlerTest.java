package io.errly;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ErrlyUncaughtExceptionHandlerTest {

    private Thread.UncaughtExceptionHandler originalHandler;

    @BeforeEach
    void saveOriginalHandler() {
        originalHandler = Thread.getDefaultUncaughtExceptionHandler();
    }

    @AfterEach
    void restoreOriginalHandler() {
        Thread.setDefaultUncaughtExceptionHandler(originalHandler);
    }

    @Test
    void sendsPayloadOnUncaughtException() {
        ErrorSender sender = mock(ErrorSender.class);
        ErrlyProperties props = mock(ErrlyProperties.class);
        when(props.isEnabled()).thenReturn(true);
        when(props.isCaptureUncaughtExceptions()).thenReturn(true);

        new ErrlyUncaughtExceptionHandler(sender, props);

        RuntimeException ex = new RuntimeException("boom");
        Thread.getDefaultUncaughtExceptionHandler()
            .uncaughtException(Thread.currentThread(), ex);

        ArgumentCaptor<ErrorPayload> captor = ArgumentCaptor.forClass(ErrorPayload.class);
        verify(sender).sendAsync(captor.capture());
        assertThat(captor.getValue().getMessage()).isEqualTo("boom");
        assertThat(captor.getValue().getExceptionClass()).isEqualTo("java.lang.RuntimeException");
        assertThat(captor.getValue().getRequest()).isNull();
    }

    @Test
    void doesNotSendWhenDisabled() {
        ErrorSender sender = mock(ErrorSender.class);
        ErrlyProperties props = mock(ErrlyProperties.class);
        when(props.isEnabled()).thenReturn(false);

        new ErrlyUncaughtExceptionHandler(sender, props);

        Thread.getDefaultUncaughtExceptionHandler()
            .uncaughtException(Thread.currentThread(), new RuntimeException("ignored"));

        verify(sender, never()).sendAsync(any(ErrorPayload.class));
    }

    @Test
    void doesNotSendWhenCaptureUncaughtExceptionsDisabled() {
        ErrorSender sender = mock(ErrorSender.class);
        ErrlyProperties props = mock(ErrlyProperties.class);
        when(props.isEnabled()).thenReturn(true);
        when(props.isCaptureUncaughtExceptions()).thenReturn(false);

        new ErrlyUncaughtExceptionHandler(sender, props);

        Thread.getDefaultUncaughtExceptionHandler()
            .uncaughtException(Thread.currentThread(), new RuntimeException("should not be sent"));

        verify(sender, never()).sendAsync(any(ErrorPayload.class));
    }

    @Test
    void delegatesToPreviousHandler() {
        ErrorSender sender = mock(ErrorSender.class);
        ErrlyProperties props = mock(ErrlyProperties.class);
        when(props.isEnabled()).thenReturn(true);
        when(props.isCaptureUncaughtExceptions()).thenReturn(true);

        Thread.UncaughtExceptionHandler previous = mock(Thread.UncaughtExceptionHandler.class);
        Thread.setDefaultUncaughtExceptionHandler(previous);

        new ErrlyUncaughtExceptionHandler(sender, props);

        RuntimeException ex = new RuntimeException("delegated");
        Thread.getDefaultUncaughtExceptionHandler()
            .uncaughtException(Thread.currentThread(), ex);

        verify(previous).uncaughtException(Thread.currentThread(), ex);
    }

    @Test
    void doesNotThrowWhenNoPreviousHandler() {
        ErrorSender sender = mock(ErrorSender.class);
        ErrlyProperties props = mock(ErrlyProperties.class);
        when(props.isEnabled()).thenReturn(true);
        when(props.isCaptureUncaughtExceptions()).thenReturn(true);

        Thread.setDefaultUncaughtExceptionHandler(null);
        ErrlyUncaughtExceptionHandler handler = new ErrlyUncaughtExceptionHandler(sender, props);

        assertThatCode(() ->
            handler.uncaughtException(Thread.currentThread(), new RuntimeException("no previous"))
        ).doesNotThrowAnyException();
    }
}

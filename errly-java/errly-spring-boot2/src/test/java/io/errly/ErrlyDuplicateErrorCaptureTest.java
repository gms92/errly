package io.errly;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.ThrowableProxy;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class ErrlyDuplicateErrorCaptureTest {

    @Test
    void httpExceptionCapturedByHandlerIsNotSentAgainByLogger() {
        ErrorSender sender = mock(ErrorSender.class);
        ErrlyProperties props = mock(ErrlyProperties.class);
        when(props.isEnabled()).thenReturn(true);

        ErrlyExceptionHandler handler = new ErrlyExceptionHandler(sender, mock(BodyMasker.class), props);
        ErrlyLogbackAppender appender = new ErrlyLogbackAppender(sender, props);
        appender.start();

        RuntimeException ex = new RuntimeException("boom");
        assertThatThrownBy(() -> handler.handle(ex, null)).isInstanceOf(RuntimeException.class);

        ILoggingEvent event = mock(ILoggingEvent.class);
        when(event.getLevel()).thenReturn(Level.ERROR);
        when(event.getThrowableProxy()).thenReturn(new ThrowableProxy(ex));

        appender.doAppend(event);

        verify(sender, times(1)).sendAsync(any(ErrorPayload.class));
    }

    @Test
    void sameThrowableLoggedMultipleTimesAfterHandlerIsStillSentOnlyOnce() {
        ErrorSender sender = mock(ErrorSender.class);
        ErrlyProperties props = mock(ErrlyProperties.class);
        when(props.isEnabled()).thenReturn(true);

        ErrlyExceptionHandler handler = new ErrlyExceptionHandler(sender, mock(BodyMasker.class), props);
        ErrlyLogbackAppender appender = new ErrlyLogbackAppender(sender, props);
        appender.start();

        RuntimeException ex = new RuntimeException("boom");
        assertThatThrownBy(() -> handler.handle(ex, null)).isInstanceOf(RuntimeException.class);

        ILoggingEvent firstEvent = mock(ILoggingEvent.class);
        when(firstEvent.getLevel()).thenReturn(Level.ERROR);
        when(firstEvent.getThrowableProxy()).thenReturn(new ThrowableProxy(ex));

        ILoggingEvent secondEvent = mock(ILoggingEvent.class);
        when(secondEvent.getLevel()).thenReturn(Level.ERROR);
        when(secondEvent.getThrowableProxy()).thenReturn(new ThrowableProxy(ex));

        appender.doAppend(firstEvent);
        appender.doAppend(secondEvent);

        verify(sender, times(1)).sendAsync(any(ErrorPayload.class));
    }

    @Test
    void causeLoggedAfterWrapperHandledIsStillSentOnlyOnce() {
        ErrorSender sender = mock(ErrorSender.class);
        ErrlyProperties props = mock(ErrlyProperties.class);
        when(props.isEnabled()).thenReturn(true);

        ErrlyExceptionHandler handler = new ErrlyExceptionHandler(sender, mock(BodyMasker.class), props);
        ErrlyLogbackAppender appender = new ErrlyLogbackAppender(sender, props);
        appender.start();

        RuntimeException cause = new RuntimeException("json parse failed");
        OutboundHttpException wrapper =
            new OutboundHttpException("GET", "https://api.example.com/orders/42", 502, cause);

        assertThatThrownBy(() -> handler.handle(wrapper, null)).isInstanceOf(RuntimeException.class);

        ILoggingEvent event = mock(ILoggingEvent.class);
        when(event.getLevel()).thenReturn(Level.ERROR);
        when(event.getThrowableProxy()).thenReturn(new ThrowableProxy(cause));

        appender.doAppend(event);

        verify(sender, times(1)).sendAsync(any(ErrorPayload.class));
    }
}

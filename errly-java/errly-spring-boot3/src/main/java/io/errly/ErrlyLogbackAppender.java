package io.errly;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.ThrowableProxy;
import ch.qos.logback.core.AppenderBase;

public class ErrlyLogbackAppender extends AppenderBase<ILoggingEvent> {

    private final ErrorSender errorSender;
    private final ErrlyProperties properties;

    public ErrlyLogbackAppender(ErrorSender errorSender, ErrlyProperties properties) {
        this.errorSender = errorSender;
        this.properties = properties;
    }

    @Override
    protected void append(ILoggingEvent event) {
        if (!event.getLevel().isGreaterOrEqual(Level.ERROR)) {
            return;
        }
        if (event.getThrowableProxy() instanceof ThrowableProxy) {
            Throwable throwable = ((ThrowableProxy) event.getThrowableProxy()).getThrowable();
            if (ErrorCaptureDeduplicator.isCaptured(throwable)) {
                return;
            }
            errorSender.sendAsync(ErrorPayload.from(throwable, properties.getSourceCodePackages()));
        }
    }
}

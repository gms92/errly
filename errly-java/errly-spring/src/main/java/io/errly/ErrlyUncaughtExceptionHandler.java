package io.errly;

public class ErrlyUncaughtExceptionHandler implements Thread.UncaughtExceptionHandler {

    private final ErrorSender sender;
    private final ErrlyProperties properties;
    private final Thread.UncaughtExceptionHandler previous;

    public ErrlyUncaughtExceptionHandler(ErrorSender sender, ErrlyProperties properties) {
        this.sender = sender;
        this.properties = properties;
        this.previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(this);
    }

    @Override
    public void uncaughtException(Thread thread, Throwable throwable) {
        if (properties.isEnabled() && properties.isCaptureUncaughtExceptions()) {
            ErrorCaptureDeduplicator.markCaptured(throwable);
            sender.sendAsync(ErrorPayload.from(throwable, properties.getSourceCodePackages()));
        }
        if (previous != null) {
            previous.uncaughtException(thread, throwable);
        }
    }
}

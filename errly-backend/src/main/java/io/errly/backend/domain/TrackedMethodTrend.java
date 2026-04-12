package io.errly.backend.domain;

import java.time.Instant;

public class TrackedMethodTrend {

    private long currentWindowExecutions = 0L;
    private long previousWindowExecutions = 0L;
    private long currentWindowErrors = 0L;
    private long previousWindowErrors = 0L;
    private Instant windowStart;
    private Instant previousWindowStart;

    public long getCurrentWindowExecutions() {
        return currentWindowExecutions;
    }

    public void setCurrentWindowExecutions(long currentWindowExecutions) {
        this.currentWindowExecutions = currentWindowExecutions;
    }

    public long getPreviousWindowExecutions() {
        return previousWindowExecutions;
    }

    public void setPreviousWindowExecutions(long previousWindowExecutions) {
        this.previousWindowExecutions = previousWindowExecutions;
    }

    public long getCurrentWindowErrors() {
        return currentWindowErrors;
    }

    public void setCurrentWindowErrors(long currentWindowErrors) {
        this.currentWindowErrors = currentWindowErrors;
    }

    public long getPreviousWindowErrors() {
        return previousWindowErrors;
    }

    public void setPreviousWindowErrors(long previousWindowErrors) {
        this.previousWindowErrors = previousWindowErrors;
    }

    public Instant getWindowStart() {
        return windowStart;
    }

    public void setWindowStart(Instant windowStart) {
        this.windowStart = windowStart;
    }

    public Instant getPreviousWindowStart() {
        return previousWindowStart;
    }

    public void setPreviousWindowStart(Instant previousWindowStart) {
        this.previousWindowStart = previousWindowStart;
    }
}

package io.errly;

import java.time.Instant;

public class TrackedMethodPayload {

    private final String group;
    private final String className;
    private final String methodName;
    private final long durationMs;
    private final String status;
    private final Instant timestamp;

    public TrackedMethodPayload(String group,
                                String className,
                                String methodName,
                                long durationMs,
                                String status,
                                Instant timestamp) {
        this.group = group;
        this.className = className;
        this.methodName = methodName;
        this.durationMs = durationMs;
        this.status = status;
        this.timestamp = timestamp;
    }

    public String group() {
        return group;
    }

    public String getGroup() {
        return group;
    }

    public String className() {
        return className;
    }

    public String getClassName() {
        return className;
    }

    public String methodName() {
        return methodName;
    }

    public String getMethodName() {
        return methodName;
    }

    public long durationMs() {
        return durationMs;
    }

    public long getDurationMs() {
        return durationMs;
    }

    public String status() {
        return status;
    }

    public String getStatus() {
        return status;
    }

    public Instant timestamp() {
        return timestamp;
    }

    public Instant getTimestamp() {
        return timestamp;
    }
}

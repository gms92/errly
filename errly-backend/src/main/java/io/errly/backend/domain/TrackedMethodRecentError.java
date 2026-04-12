package io.errly.backend.domain;

import java.time.Instant;

public class TrackedMethodRecentError {

    private Instant timestamp;
    private long durationMs;
    private String status = "";
    private String note = "";

    public TrackedMethodRecentError() {
    }

    public TrackedMethodRecentError(Instant timestamp, long durationMs, String status, String note) {
        this.timestamp = timestamp;
        this.durationMs = durationMs;
        this.status = status;
        this.note = note;
    }

    public Instant getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(Instant timestamp) {
        this.timestamp = timestamp;
    }

    public long getDurationMs() {
        return durationMs;
    }

    public void setDurationMs(long durationMs) {
        this.durationMs = durationMs;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
    }
}

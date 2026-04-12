package io.errly.backend.domain;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Document(collection = "tracked_methods")
public class TrackedMethodDocument {

    @Id
    private String id = java.util.UUID.randomUUID().toString();
    private String projectId;
    private String group;
    private String className;
    private String methodName;
    private long executionCount = 0L;
    private long errorCount = 0L;
    private long totalDurationMs = 0L;
    private long minDurationMs = -1L;
    private long maxDurationMs = 0L;
    private Instant firstSeenAt;
    private Instant lastSeenAt;
    private TrackedMethodTrend trend = new TrackedMethodTrend();
    private List<TrackedMethodRecentError> recentErrors = new ArrayList<>();

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getProjectId() {
        return projectId;
    }

    public void setProjectId(String projectId) {
        this.projectId = projectId;
    }

    public String getGroup() {
        return group;
    }

    public void setGroup(String group) {
        this.group = group;
    }

    public String getClassName() {
        return className;
    }

    public void setClassName(String className) {
        this.className = className;
    }

    public String getMethodName() {
        return methodName;
    }

    public void setMethodName(String methodName) {
        this.methodName = methodName;
    }

    public long getExecutionCount() {
        return executionCount;
    }

    public void setExecutionCount(long executionCount) {
        this.executionCount = executionCount;
    }

    public long getErrorCount() {
        return errorCount;
    }

    public void setErrorCount(long errorCount) {
        this.errorCount = errorCount;
    }

    public long getTotalDurationMs() {
        return totalDurationMs;
    }

    public void setTotalDurationMs(long totalDurationMs) {
        this.totalDurationMs = totalDurationMs;
    }

    public long getMinDurationMs() {
        return minDurationMs;
    }

    public void setMinDurationMs(long minDurationMs) {
        this.minDurationMs = minDurationMs;
    }

    public long getMaxDurationMs() {
        return maxDurationMs;
    }

    public void setMaxDurationMs(long maxDurationMs) {
        this.maxDurationMs = maxDurationMs;
    }

    public Instant getFirstSeenAt() {
        return firstSeenAt;
    }

    public void setFirstSeenAt(Instant firstSeenAt) {
        this.firstSeenAt = firstSeenAt;
    }

    public Instant getLastSeenAt() {
        return lastSeenAt;
    }

    public void setLastSeenAt(Instant lastSeenAt) {
        this.lastSeenAt = lastSeenAt;
    }

    public TrackedMethodTrend getTrend() {
        if (trend == null) {
            trend = new TrackedMethodTrend();
        }
        return trend;
    }

    public void setTrend(TrackedMethodTrend trend) {
        this.trend = trend;
    }

    public List<TrackedMethodRecentError> getRecentErrors() {
        if (recentErrors == null) {
            recentErrors = new ArrayList<>();
        }
        return recentErrors;
    }

    public void setRecentErrors(List<TrackedMethodRecentError> recentErrors) {
        this.recentErrors = recentErrors;
    }
}

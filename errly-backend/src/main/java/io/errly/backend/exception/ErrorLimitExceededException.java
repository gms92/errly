package io.errly.backend.exception;

import io.errly.backend.domain.Plan;

public class ErrorLimitExceededException extends RuntimeException {

    private final Plan plan;
    private final long limit;

    public ErrorLimitExceededException(Plan plan, long limit) {
        super("Monthly error limit exceeded");
        this.plan = plan;
        this.limit = limit;
    }

    public Plan getPlan() { return plan; }
    public long getLimit() { return limit; }
}

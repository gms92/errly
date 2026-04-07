package io.errly.backend.domain;

public final class PlanLimits {

    public static final long FREE_LIMIT     = 5_000L;
    public static final long PRO_LIMIT      = 50_000L;
    public static final long BUSINESS_LIMIT = Long.MAX_VALUE;

    private PlanLimits() {}

    public static long forPlan(Plan plan) {
        return switch (plan) {
            case FREE     -> FREE_LIMIT;
            case PRO      -> PRO_LIMIT;
            case BUSINESS -> BUSINESS_LIMIT;
        };
    }

    public static long warningThreshold(long limit) {
        return (long) Math.ceil(limit * 0.8);
    }

    public static final int FREE_RETENTION_DAYS     = 7;
    public static final int PRO_RETENTION_DAYS      = 30;
    public static final int BUSINESS_RETENTION_DAYS = 90;

    public static int retentionDaysForPlan(Plan plan) {
        return switch (plan) {
            case FREE     -> FREE_RETENTION_DAYS;
            case PRO      -> PRO_RETENTION_DAYS;
            case BUSINESS -> BUSINESS_RETENTION_DAYS;
        };
    }
}

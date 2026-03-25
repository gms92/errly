package io.errly.backend.service;

import io.errly.backend.domain.Plan;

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
}

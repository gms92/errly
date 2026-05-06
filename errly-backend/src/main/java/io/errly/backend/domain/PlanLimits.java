package io.errly.backend.domain;

public final class PlanLimits {

    public static final long FREE_LIMIT = 5_000L;
    public static final long PRO_LIMIT = 50_000L;

    public static final int FREE_RETENTION_DAYS = 7;
    public static final int PRO_RETENTION_DAYS = 30;

    public static final int FREE_PROJECT_LIMIT = 1;
    public static final int PRO_PROJECT_LIMIT = 10;

    public static final int FREE_ALERT_EMAIL_RECIPIENT_LIMIT = 1;
    public static final int PRO_ALERT_EMAIL_RECIPIENT_LIMIT = 5;

    public static final int FREE_EMAIL_ALERT_LIMIT_PER_PERIOD = 50;
    public static final int PRO_EMAIL_ALERT_LIMIT_PER_PERIOD = Integer.MAX_VALUE;

    public static final int FREE_AI_ANALYSIS_LIMIT_PER_PERIOD = 0;
    public static final int PRO_AI_ANALYSIS_LIMIT_PER_PERIOD = 500;

    private PlanLimits() {}

    public static long forPlan(Plan plan) {
        return switch (plan) {
            case FREE -> FREE_LIMIT;
            case PRO -> PRO_LIMIT;
        };
    }

    public static long warningThreshold(long limit) {
        return (long) Math.ceil(limit * 0.8);
    }

    public static int retentionDaysForPlan(Plan plan) {
        return switch (plan) {
            case FREE -> FREE_RETENTION_DAYS;
            case PRO -> PRO_RETENTION_DAYS;
        };
    }

    public static int projectLimitForPlan(Plan plan) {
        return switch (plan) {
            case FREE -> FREE_PROJECT_LIMIT;
            case PRO -> PRO_PROJECT_LIMIT;
        };
    }

    public static int alertEmailRecipientLimitForPlan(Plan plan) {
        return switch (plan) {
            case FREE -> FREE_ALERT_EMAIL_RECIPIENT_LIMIT;
            case PRO -> PRO_ALERT_EMAIL_RECIPIENT_LIMIT;
        };
    }

    public static int emailAlertLimitPerPeriodForPlan(Plan plan) {
        return switch (plan) {
            case FREE -> FREE_EMAIL_ALERT_LIMIT_PER_PERIOD;
            case PRO -> PRO_EMAIL_ALERT_LIMIT_PER_PERIOD;
        };
    }

    public static int aiAnalysisLimitPerPeriodForPlan(Plan plan) {
        return switch (plan) {
            case FREE -> FREE_AI_ANALYSIS_LIMIT_PER_PERIOD;
            case PRO -> PRO_AI_ANALYSIS_LIMIT_PER_PERIOD;
        };
    }
}

package io.errly.backend.domain;

import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
@Table(name = "subscriptions")
public class Subscription {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    @Column(name = "user_id", nullable = false, unique = true)
    private String userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Plan plan;

    @Column(name = "billing_anchor_day", nullable = false)
    private int billingAnchorDay;

    @Column(name = "current_period_start", nullable = false)
    private LocalDate currentPeriodStart;

    @Column(name = "current_period_end", nullable = false)
    private LocalDate currentPeriodEnd;

    @Column(name = "error_count_current_period", nullable = false)
    private long errorCountCurrentPeriod;

    @Column(name = "warning_email_sent", nullable = false)
    private boolean warningEmailSent;

    @Column(name = "limit_email_sent", nullable = false)
    private boolean limitEmailSent;

    @Column(name = "email_alert_count_current_period", nullable = false)
    private long emailAlertCountCurrentPeriod;

    @Column(name = "ai_analysis_count_current_period", nullable = false)
    private long aiAnalysisCountCurrentPeriod;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private SubscriptionStatus status;

    @Column(name = "payment_provider")
    private String paymentProvider;

    @Column(name = "external_subscription_id")
    private String externalSubscriptionId;

    @Column(name = "cancel_at_period_end", nullable = false)
    private boolean cancelAtPeriodEnd;

    @Column(name = "scheduled_cancel_at")
    private LocalDate scheduledCancelAt;

    // getters and setters

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = userId; }

    public Plan getPlan() { return plan; }
    public void setPlan(Plan plan) { this.plan = plan; }

    public int getBillingAnchorDay() { return billingAnchorDay; }
    public void setBillingAnchorDay(int billingAnchorDay) { this.billingAnchorDay = billingAnchorDay; }

    public LocalDate getCurrentPeriodStart() { return currentPeriodStart; }
    public void setCurrentPeriodStart(LocalDate currentPeriodStart) { this.currentPeriodStart = currentPeriodStart; }

    public LocalDate getCurrentPeriodEnd() { return currentPeriodEnd; }
    public void setCurrentPeriodEnd(LocalDate currentPeriodEnd) { this.currentPeriodEnd = currentPeriodEnd; }

    public long getErrorCountCurrentPeriod() { return errorCountCurrentPeriod; }
    public void setErrorCountCurrentPeriod(long errorCountCurrentPeriod) { this.errorCountCurrentPeriod = errorCountCurrentPeriod; }

    public boolean isWarningEmailSent() { return warningEmailSent; }
    public void setWarningEmailSent(boolean warningEmailSent) { this.warningEmailSent = warningEmailSent; }

    public boolean isLimitEmailSent() { return limitEmailSent; }
    public void setLimitEmailSent(boolean limitEmailSent) { this.limitEmailSent = limitEmailSent; }

    public long getEmailAlertCountCurrentPeriod() { return emailAlertCountCurrentPeriod; }
    public void setEmailAlertCountCurrentPeriod(long emailAlertCountCurrentPeriod) { this.emailAlertCountCurrentPeriod = emailAlertCountCurrentPeriod; }

    public long getAiAnalysisCountCurrentPeriod() { return aiAnalysisCountCurrentPeriod; }
    public void setAiAnalysisCountCurrentPeriod(long aiAnalysisCountCurrentPeriod) { this.aiAnalysisCountCurrentPeriod = aiAnalysisCountCurrentPeriod; }

    public SubscriptionStatus getStatus() { return status; }
    public void setStatus(SubscriptionStatus status) { this.status = status; }

    public String getPaymentProvider() { return paymentProvider; }
    public void setPaymentProvider(String paymentProvider) { this.paymentProvider = paymentProvider; }

    public String getExternalSubscriptionId() { return externalSubscriptionId; }
    public void setExternalSubscriptionId(String externalSubscriptionId) { this.externalSubscriptionId = externalSubscriptionId; }

    public boolean isCancelAtPeriodEnd() { return cancelAtPeriodEnd; }
    public void setCancelAtPeriodEnd(boolean cancelAtPeriodEnd) { this.cancelAtPeriodEnd = cancelAtPeriodEnd; }

    public LocalDate getScheduledCancelAt() { return scheduledCancelAt; }
    public void setScheduledCancelAt(LocalDate scheduledCancelAt) { this.scheduledCancelAt = scheduledCancelAt; }
}

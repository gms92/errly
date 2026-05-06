package io.errly.backend.boundaries;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;
import java.util.List;

public class UpdateAlertSettingsRequest {

    private boolean alertEmailsEnabled;
    private boolean slackAlertsEnabled;
    private String slackChannelId;
    private String slackChannelName;

    @Size(max = 5)
    @Valid
    private List<@Email String> alertEmails;

    public boolean isAlertEmailsEnabled() { return alertEmailsEnabled; }
    public void setAlertEmailsEnabled(boolean alertEmailsEnabled) { this.alertEmailsEnabled = alertEmailsEnabled; }
    public boolean isSlackAlertsEnabled() { return slackAlertsEnabled; }
    public void setSlackAlertsEnabled(boolean slackAlertsEnabled) { this.slackAlertsEnabled = slackAlertsEnabled; }
    public String getSlackChannelId() { return slackChannelId; }
    public void setSlackChannelId(String slackChannelId) { this.slackChannelId = slackChannelId; }
    public String getSlackChannelName() { return slackChannelName; }
    public void setSlackChannelName(String slackChannelName) { this.slackChannelName = slackChannelName; }
    public List<String> getAlertEmails() { return alertEmails; }
    public void setAlertEmails(List<String> alertEmails) { this.alertEmails = alertEmails; }
}

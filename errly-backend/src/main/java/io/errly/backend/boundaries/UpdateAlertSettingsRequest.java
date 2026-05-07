package io.errly.backend.boundaries;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;
import java.util.List;

public class UpdateAlertSettingsRequest {

    private boolean alertEmailsEnabled;
    private boolean slackAlertsEnabled;
    private boolean discordAlertsEnabled;
    private String slackChannelId;
    private String slackChannelName;
    private String discordGuildId;
    private String discordGuildName;
    private String discordChannelId;
    private String discordChannelName;

    @Size(max = 5)
    @Valid
    private List<@Email String> alertEmails;

    public boolean isAlertEmailsEnabled() { return alertEmailsEnabled; }
    public void setAlertEmailsEnabled(boolean alertEmailsEnabled) { this.alertEmailsEnabled = alertEmailsEnabled; }
    public boolean isSlackAlertsEnabled() { return slackAlertsEnabled; }
    public void setSlackAlertsEnabled(boolean slackAlertsEnabled) { this.slackAlertsEnabled = slackAlertsEnabled; }
    public boolean isDiscordAlertsEnabled() { return discordAlertsEnabled; }
    public void setDiscordAlertsEnabled(boolean discordAlertsEnabled) { this.discordAlertsEnabled = discordAlertsEnabled; }
    public String getSlackChannelId() { return slackChannelId; }
    public void setSlackChannelId(String slackChannelId) { this.slackChannelId = slackChannelId; }
    public String getSlackChannelName() { return slackChannelName; }
    public void setSlackChannelName(String slackChannelName) { this.slackChannelName = slackChannelName; }
    public String getDiscordGuildId() { return discordGuildId; }
    public void setDiscordGuildId(String discordGuildId) { this.discordGuildId = discordGuildId; }
    public String getDiscordGuildName() { return discordGuildName; }
    public void setDiscordGuildName(String discordGuildName) { this.discordGuildName = discordGuildName; }
    public String getDiscordChannelId() { return discordChannelId; }
    public void setDiscordChannelId(String discordChannelId) { this.discordChannelId = discordChannelId; }
    public String getDiscordChannelName() { return discordChannelName; }
    public void setDiscordChannelName(String discordChannelName) { this.discordChannelName = discordChannelName; }
    public List<String> getAlertEmails() { return alertEmails; }
    public void setAlertEmails(List<String> alertEmails) { this.alertEmails = alertEmails; }
}

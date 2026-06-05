package io.errly.backend.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "projects")
public class Project {

    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    @Column(nullable = false)
    private String name;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    private Instant createdAt = Instant.now();

    private boolean alertEmailsEnabled = false;
    private boolean slackAlertsEnabled = false;
    private boolean discordAlertsEnabled = false;
    private boolean telegramAlertsEnabled = false;
    private String slackChannelId;
    private String slackChannelName;
    private String discordGuildId;
    private String discordGuildName;
    private String discordChannelId;
    private String discordChannelName;
    private String telegramChatId;
    private String telegramChatTitle;
    private String telegramChatType;

    @ElementCollection
    @CollectionTable(name = "project_alert_emails", joinColumns = @JoinColumn(name = "project_id"))
    @Column(name = "email")
    private List<String> alertEmails = new ArrayList<>();

    public String getId() { return id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }
    public Instant getCreatedAt() { return createdAt; }
    public boolean isAlertEmailsEnabled() { return alertEmailsEnabled; }
    public void setAlertEmailsEnabled(boolean alertEmailsEnabled) { this.alertEmailsEnabled = alertEmailsEnabled; }
    public boolean isSlackAlertsEnabled() { return slackAlertsEnabled; }
    public void setSlackAlertsEnabled(boolean slackAlertsEnabled) { this.slackAlertsEnabled = slackAlertsEnabled; }
    public boolean isDiscordAlertsEnabled() { return discordAlertsEnabled; }
    public void setDiscordAlertsEnabled(boolean discordAlertsEnabled) { this.discordAlertsEnabled = discordAlertsEnabled; }
    public boolean isTelegramAlertsEnabled() { return telegramAlertsEnabled; }
    public void setTelegramAlertsEnabled(boolean telegramAlertsEnabled) { this.telegramAlertsEnabled = telegramAlertsEnabled; }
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
    public String getTelegramChatId() { return telegramChatId; }
    public void setTelegramChatId(String telegramChatId) { this.telegramChatId = telegramChatId; }
    public String getTelegramChatTitle() { return telegramChatTitle; }
    public void setTelegramChatTitle(String telegramChatTitle) { this.telegramChatTitle = telegramChatTitle; }
    public String getTelegramChatType() { return telegramChatType; }
    public void setTelegramChatType(String telegramChatType) { this.telegramChatType = telegramChatType; }
    public List<String> getAlertEmails() { return alertEmails; }
    public void setAlertEmails(List<String> alertEmails) { this.alertEmails = alertEmails; }
}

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
    private String slackChannelId;
    private String slackChannelName;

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
    public String getSlackChannelId() { return slackChannelId; }
    public void setSlackChannelId(String slackChannelId) { this.slackChannelId = slackChannelId; }
    public String getSlackChannelName() { return slackChannelName; }
    public void setSlackChannelName(String slackChannelName) { this.slackChannelName = slackChannelName; }
    public List<String> getAlertEmails() { return alertEmails; }
    public void setAlertEmails(List<String> alertEmails) { this.alertEmails = alertEmails; }
}

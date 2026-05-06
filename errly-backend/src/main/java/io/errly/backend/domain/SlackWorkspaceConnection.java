package io.errly.backend.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "slack_workspace_connections")
public class SlackWorkspaceConnection {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    @Column(name = "user_id", nullable = false, unique = true)
    private String userId;

    @Column(name = "slack_team_id", nullable = false, unique = true)
    private String slackTeamId;

    @Column(name = "slack_team_name", nullable = false)
    private String slackTeamName;

    @Column(name = "bot_access_token", nullable = false)
    private String botAccessToken;

    @Column(name = "bot_user_id", nullable = false)
    private String botUserId;

    @Column(name = "installed_at", nullable = false)
    private Instant installedAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = userId; }
    public String getSlackTeamId() { return slackTeamId; }
    public void setSlackTeamId(String slackTeamId) { this.slackTeamId = slackTeamId; }
    public String getSlackTeamName() { return slackTeamName; }
    public void setSlackTeamName(String slackTeamName) { this.slackTeamName = slackTeamName; }
    public String getBotAccessToken() { return botAccessToken; }
    public void setBotAccessToken(String botAccessToken) { this.botAccessToken = botAccessToken; }
    public String getBotUserId() { return botUserId; }
    public void setBotUserId(String botUserId) { this.botUserId = botUserId; }
    public Instant getInstalledAt() { return installedAt; }
    public void setInstalledAt(Instant installedAt) { this.installedAt = installedAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}

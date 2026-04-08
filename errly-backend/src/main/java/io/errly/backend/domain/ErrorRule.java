package io.errly.backend.domain;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "error_rules", uniqueConstraints = {
    @UniqueConstraint(columnNames = {"project_id", "exception_class", "request_uri"})
})
public class ErrorRule {

    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    @Column(name = "project_id", nullable = false)
    private String projectId;

    @Column(name = "exception_class", nullable = false)
    private String exceptionClass;

    @Column(name = "request_uri", nullable = false)
    private String requestUri;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ErrorRuleStatus status;

    private Instant createdAt = Instant.now();

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getProjectId() { return projectId; }
    public void setProjectId(String projectId) { this.projectId = projectId; }
    public String getExceptionClass() { return exceptionClass; }
    public void setExceptionClass(String exceptionClass) { this.exceptionClass = exceptionClass; }
    public String getRequestUri() { return requestUri; }
    public void setRequestUri(String requestUri) { this.requestUri = requestUri; }
    public ErrorRuleStatus getStatus() { return status; }
    public void setStatus(ErrorRuleStatus status) { this.status = status; }
    public Instant getCreatedAt() { return createdAt; }
}

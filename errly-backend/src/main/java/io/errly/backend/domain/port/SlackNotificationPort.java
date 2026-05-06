package io.errly.backend.domain.port;

import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.Project;
import io.errly.backend.domain.SlackWorkspaceConnection;

public interface SlackNotificationPort {
    void sendNewErrorAlert(Project project, ErrorDocument error, SlackWorkspaceConnection connection);
    void sendSpikeAlert(Project project, ErrorDocument error, SlackWorkspaceConnection connection);
    void sendResolvedReturnedAlert(Project project, ErrorDocument error, SlackWorkspaceConnection connection);
}

package io.errly.backend.domain.port;

import io.errly.backend.domain.DiscordConnection;
import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.Project;

public interface DiscordNotificationPort {
    void sendNewErrorAlert(Project project, ErrorDocument error, DiscordConnection connection);
    void sendSpikeAlert(Project project, ErrorDocument error, DiscordConnection connection);
    void sendResolvedReturnedAlert(Project project, ErrorDocument error, DiscordConnection connection);
}

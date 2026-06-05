package io.errly.backend.domain.port;

import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.Project;
import io.errly.backend.domain.TelegramConnection;

public interface TelegramNotificationPort {
    void sendNewErrorAlert(Project project, ErrorDocument error, TelegramConnection connection);
    void sendSpikeAlert(Project project, ErrorDocument error, TelegramConnection connection);
    void sendResolvedReturnedAlert(Project project, ErrorDocument error, TelegramConnection connection);
}

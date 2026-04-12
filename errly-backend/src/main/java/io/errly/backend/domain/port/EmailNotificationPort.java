package io.errly.backend.domain.port;

import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.Project;
import io.errly.backend.domain.Subscription;
import io.errly.backend.domain.TrackedMethodDocument;

public interface EmailNotificationPort {
    void sendWarningEmail(String recipientEmail, Subscription subscription);
    void sendLimitReachedEmail(String recipientEmail, Subscription subscription);
    void sendNewErrorAlert(Project project, ErrorDocument error);
    void sendSpikeAlert(Project project, ErrorDocument error);
    void sendResolvedReturnedAlert(Project project, ErrorDocument error);
    void sendTrackedMethodAlert(Project project, TrackedMethodDocument trackedMethod);
}

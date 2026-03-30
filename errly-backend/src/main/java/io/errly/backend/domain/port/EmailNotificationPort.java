package io.errly.backend.domain.port;

import io.errly.backend.domain.Subscription;

public interface EmailNotificationPort {
    void sendWarningEmail(String recipientEmail, Subscription subscription);
    void sendLimitReachedEmail(String recipientEmail, Subscription subscription);
}

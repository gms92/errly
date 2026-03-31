package io.errly.backend.boundaries;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;
import java.util.List;

public class UpdateAlertSettingsRequest {

    private boolean alertEmailsEnabled;

    @Size(max = 5)
    @Valid
    private List<@Email String> alertEmails;

    public boolean isAlertEmailsEnabled() { return alertEmailsEnabled; }
    public void setAlertEmailsEnabled(boolean alertEmailsEnabled) { this.alertEmailsEnabled = alertEmailsEnabled; }
    public List<String> getAlertEmails() { return alertEmails; }
    public void setAlertEmails(List<String> alertEmails) { this.alertEmails = alertEmails; }
}

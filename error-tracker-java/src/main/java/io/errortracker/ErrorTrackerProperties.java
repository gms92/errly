package io.errortracker;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "error-tracker")
public class ErrorTrackerProperties {

    private String apiKey;
    private String endpoint = "https://api.errortracker.io/errors";
    private boolean httpInterceptionEnabled = true;

    public String getApiKey() { return apiKey; }
    public void setApiKey(String apiKey) { this.apiKey = apiKey; }

    public String getEndpoint() { return endpoint; }
    public void setEndpoint(String endpoint) { this.endpoint = endpoint; }

    public boolean isHttpInterceptionEnabled() { return httpInterceptionEnabled; }
    public void setHttpInterceptionEnabled(boolean httpInterceptionEnabled) {
        this.httpInterceptionEnabled = httpInterceptionEnabled;
    }
}

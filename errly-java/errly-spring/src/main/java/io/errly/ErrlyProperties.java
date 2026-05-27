package io.errly;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "errly")
public class ErrlyProperties {

    private String apiKey;
    private String endpoint = "https://api.errly.io/errors";
    private String trackedMethodEndpoint = "https://api.errly.io/api/tracked-methods";
    private boolean enabled = true;
    private boolean trackedMethodsEnabled = true;
    private boolean httpInterceptionEnabled = true;

    public String getApiKey() { return apiKey; }
    public void setApiKey(String apiKey) { this.apiKey = apiKey; }

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }

    public String getEndpoint() { return endpoint; }
    public void setEndpoint(String endpoint) { this.endpoint = endpoint; }

    public String getTrackedMethodEndpoint() { return trackedMethodEndpoint; }
    public void setTrackedMethodEndpoint(String trackedMethodEndpoint) {
        this.trackedMethodEndpoint = trackedMethodEndpoint;
    }

    public boolean isHttpInterceptionEnabled() { return httpInterceptionEnabled; }
    public void setHttpInterceptionEnabled(boolean httpInterceptionEnabled) {
        this.httpInterceptionEnabled = httpInterceptionEnabled;
    }

    public boolean isTrackedMethodsEnabled() { return trackedMethodsEnabled; }
    public void setTrackedMethodsEnabled(boolean trackedMethodsEnabled) {
        this.trackedMethodsEnabled = trackedMethodsEnabled;
    }

    private boolean captureOutboundHttpBody = false;
    private boolean captureInboundHttpBody  = false;
    private List<String> maskFields         = java.util.Collections.emptyList();
    private List<String> sourceCodePackages = java.util.Collections.emptyList();
    private int bodyMaxChars                = 2048;
    private boolean captureUncaughtExceptions = true;

    public boolean isCaptureOutboundHttpBody() { return captureOutboundHttpBody; }
    public void setCaptureOutboundHttpBody(boolean v) { this.captureOutboundHttpBody = v; }
    public boolean isCaptureInboundHttpBody() { return captureInboundHttpBody; }
    public void setCaptureInboundHttpBody(boolean v) { this.captureInboundHttpBody = v; }
    public List<String> getMaskFields() { return maskFields; }
    public void setMaskFields(List<String> v) { this.maskFields = v; }
    public List<String> getSourceCodePackages() { return sourceCodePackages; }
    public void setSourceCodePackages(List<String> v) { this.sourceCodePackages = v; }
    public int getBodyMaxChars() { return bodyMaxChars; }
    public void setBodyMaxChars(int v) { this.bodyMaxChars = v; }
    public boolean isCaptureUncaughtExceptions() { return captureUncaughtExceptions; }
    public void setCaptureUncaughtExceptions(boolean v) { this.captureUncaughtExceptions = v; }
}

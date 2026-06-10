package io.errly.backend.domain;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

@Document(collection = "errors")
public class ErrorDocument {

    @Id
    private String id = java.util.UUID.randomUUID().toString();
    private String projectId;
    private String exceptionClass;
    private String message;
    private String stacktrace;
    private String topClass;
    private String topMethod;
    private int topLine;
    private String analysis;
    private ErrorAnalysisStatus analysisStatus;
    private String analysisCategory;
    private String whatIsIt;
    private String whyItHappened;
    private String analysisExplanation;
    private String analysisInvestigationPrompt;
    private String clientInputLikelyCause;
    private String clientInputNextCheck;
    private String analysisModel;
    private Instant analysisGeneratedAt;
    private long count = 1;
    private Instant firstSeenAt;
    private Instant lastSeenAt;
    private long recentHits = 0;
    private Instant recentWindowStart;
    private Map<String, Object> request;
    private Map<String, Object> jvm;
    private List<String> outboundRequestBodies = new ArrayList<>();
    private List<String> inboundRequestBodies  = new ArrayList<>();
    private String bodyPatternAnalysis;
    private Instant lastSpikeAlertAt;
    @Indexed(expireAfterSeconds = 0)
    private Instant expiresAt;

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getProjectId() { return projectId; }
    public void setProjectId(String projectId) { this.projectId = projectId; }
    public String getExceptionClass() { return exceptionClass; }
    public void setExceptionClass(String exceptionClass) { this.exceptionClass = exceptionClass; }
    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }
    public String getStacktrace() { return stacktrace; }
    public void setStacktrace(String stacktrace) { this.stacktrace = stacktrace; }
    public String getTopClass() { return topClass; }
    public void setTopClass(String topClass) { this.topClass = topClass; }
    public String getTopMethod() { return topMethod; }
    public void setTopMethod(String topMethod) { this.topMethod = topMethod; }
    public int getTopLine() { return topLine; }
    public void setTopLine(int topLine) { this.topLine = topLine; }
    public String getAnalysis() {
        if (whatIsIt != null) {
            return whatIsIt;
        }
        if (analysisExplanation != null) {
            return analysisExplanation;
        }
        return analysis;
    }
    public void setAnalysis(String analysis) { this.analysis = analysis; }
    public ErrorAnalysisStatus getAnalysisStatus() { return analysisStatus; }
    public void setAnalysisStatus(ErrorAnalysisStatus analysisStatus) { this.analysisStatus = analysisStatus; }
    public String getAnalysisCategory() { return analysisCategory; }
    public void setAnalysisCategory(String analysisCategory) { this.analysisCategory = analysisCategory; }
    public String getWhatIsIt() {
        if (whatIsIt != null) {
            return whatIsIt;
        }
        return analysisExplanation;
    }
    public void setWhatIsIt(String whatIsIt) {
        this.whatIsIt = whatIsIt;
        this.analysis = whatIsIt;
    }
    public String getWhyItHappened() { return whyItHappened; }
    public void setWhyItHappened(String whyItHappened) { this.whyItHappened = whyItHappened; }
    public String getAnalysisExplanation() {
        if (analysisExplanation != null) {
            return analysisExplanation;
        }
        return whatIsIt;
    }
    public void setAnalysisExplanation(String analysisExplanation) {
        this.analysisExplanation = analysisExplanation;
        this.analysis = analysisExplanation;
    }
    public String getAnalysisInvestigationPrompt() { return analysisInvestigationPrompt; }
    public void setAnalysisInvestigationPrompt(String analysisInvestigationPrompt) { this.analysisInvestigationPrompt = analysisInvestigationPrompt; }
    public String getClientInputLikelyCause() { return clientInputLikelyCause; }
    public void setClientInputLikelyCause(String clientInputLikelyCause) { this.clientInputLikelyCause = clientInputLikelyCause; }
    public String getClientInputNextCheck() { return clientInputNextCheck; }
    public void setClientInputNextCheck(String clientInputNextCheck) { this.clientInputNextCheck = clientInputNextCheck; }
    public String getAnalysisModel() { return analysisModel; }
    public void setAnalysisModel(String analysisModel) { this.analysisModel = analysisModel; }
    public Instant getAnalysisGeneratedAt() { return analysisGeneratedAt; }
    public void setAnalysisGeneratedAt(Instant analysisGeneratedAt) { this.analysisGeneratedAt = analysisGeneratedAt; }
    public long getCount() { return count; }
    public void setCount(long count) { this.count = count; }
    public Instant getFirstSeenAt() { return firstSeenAt; }
    public void setFirstSeenAt(Instant firstSeenAt) { this.firstSeenAt = firstSeenAt; }
    public Instant getLastSeenAt() { return lastSeenAt; }
    public void setLastSeenAt(Instant lastSeenAt) { this.lastSeenAt = lastSeenAt; }
    public long getRecentHits() { return recentHits; }
    public void setRecentHits(long recentHits) { this.recentHits = recentHits; }
    public Instant getRecentWindowStart() { return recentWindowStart; }
    public void setRecentWindowStart(Instant recentWindowStart) { this.recentWindowStart = recentWindowStart; }
    public Map<String, Object> getRequest() { return request; }
    public void setRequest(Map<String, Object> request) { this.request = request; }
    public Map<String, Object> getJvm() { return jvm; }
    public void setJvm(Map<String, Object> jvm) { this.jvm = jvm; }
    public List<String> getOutboundRequestBodies() {
        return outboundRequestBodies != null ? outboundRequestBodies : Collections.emptyList();
    }
    public void setOutboundRequestBodies(List<String> v) { this.outboundRequestBodies = v; }
    public List<String> getInboundRequestBodies() {
        return inboundRequestBodies != null ? inboundRequestBodies : Collections.emptyList();
    }
    public void setInboundRequestBodies(List<String> v) { this.inboundRequestBodies = v; }
    public String getBodyPatternAnalysis() { return bodyPatternAnalysis; }
    public void setBodyPatternAnalysis(String v) { this.bodyPatternAnalysis = v; }
    public Instant getLastSpikeAlertAt() { return lastSpikeAlertAt; }
    public void setLastSpikeAlertAt(Instant lastSpikeAlertAt) { this.lastSpikeAlertAt = lastSpikeAlertAt; }
    public Instant getExpiresAt() { return expiresAt; }
    public void setExpiresAt(Instant expiresAt) { this.expiresAt = expiresAt; }
}

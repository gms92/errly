package io.errly.backend.domain.port;

public interface ErrorDocumentBodyPort {
    void pushOutboundBody(String documentId, String body);
    void pushInboundBody(String documentId, String body);
    void updateBodyPatternAnalysis(String documentId, String analysis);
}

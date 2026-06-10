package io.errly.backend.infrastructure.llm;

import io.errly.backend.domain.ErrorAnalysisResult;
import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.port.LlmServicePort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;

public class OpenAiLlmService implements LlmServicePort {

    private static final Logger log = LoggerFactory.getLogger(OpenAiLlmService.class);

    private final LlmProperties properties;
    private final ErrorAnalysisPromptFactory promptFactory;
    private final ErrorAnalysisValidator validator;
    private final OpenAiResponsesClient responsesClient;

    public OpenAiLlmService(
            LlmProperties properties,
            ErrorAnalysisPromptFactory promptFactory,
            ErrorAnalysisValidator validator,
            OpenAiResponsesClient responsesClient
    ) {
        this.properties = properties;
        this.promptFactory = promptFactory;
        this.validator = validator;
        this.responsesClient = responsesClient;
    }

    @Override
    public ErrorAnalysisResult analyze(ErrorDocument error) {
        if (!isEnabled()) {
            log.info("event=llm.analysis.skipped provider={} docId={} projectId={} reason=integration_disabled",
                    properties.provider(), error.getId(), error.getProjectId());
            return ErrorAnalysisResult.skipped();
        }

        try {
            log.info("event=llm.analysis.started provider={} docId={} projectId={} model={}",
                    properties.provider(), error.getId(), error.getProjectId(), properties.model());
            String prompt = promptFactory.build(error);
            String response = responsesClient.createResponse(prompt);
            ErrorAnalysisResult parsed = validator.parse(response);
            log.info("event=llm.analysis.completed provider={} docId={} projectId={} model={}",
                    properties.provider(), error.getId(), error.getProjectId(), properties.model());
            return ErrorAnalysisResult.completed(
                    parsed.category(),
                    parsed.whatIsIt(),
                    parsed.whyItHappened(),
                    parsed.investigationPrompt(),
                    properties.model(),
                    Instant.now()
            );
        } catch (RuntimeException e) {
            log.warn(
                    "event=llm.analysis.failed provider={} docId={} projectId={} model={} errorType={} message={}",
                    properties.provider(),
                    error.getId(),
                    error.getProjectId(),
                    properties.model(),
                    e.getClass().getSimpleName(),
                    e.getMessage(),
                    e
            );
            return ErrorAnalysisResult.failed();
        }
    }

    @Override
    public String analyzeBodyPattern(java.util.List<String> bodies) {
        return "Body pattern analysis skipped.";
    }

    private boolean isEnabled() {
        return properties.enabled() && properties.apiKey() != null && !properties.apiKey().isBlank();
    }
}

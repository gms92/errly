package io.errly.backend.infrastructure.llm;

import io.errly.backend.domain.ErrorAnalysisResult;
import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.port.LlmServicePort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.stereotype.Service;

import java.time.Instant;

@Service("realLlmService")
@ConditionalOnExpression("('${errly.llm.provider:}' == 'openai') and ('${errly.llm.enabled:false}' == 'true')")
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
            return ErrorAnalysisResult.skipped();
        }

        try {
            String prompt = promptFactory.build(error);
            String response = responsesClient.createResponse(prompt);
            ErrorAnalysisResult parsed = validator.parse(response);
            return ErrorAnalysisResult.completed(
                    parsed.summary(),
                    parsed.probableRootCause(),
                    parsed.alternativeHypotheses(),
                    parsed.observedEvidence(),
                    parsed.validationSteps(),
                    parsed.suggestedFix(),
                    parsed.confidence(),
                    properties.model(),
                    Instant.now()
            );
        } catch (RuntimeException e) {
            log.warn(
                    "OpenAI error analysis failed: provider={} model={} errorType={} message={}",
                    properties.provider(),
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

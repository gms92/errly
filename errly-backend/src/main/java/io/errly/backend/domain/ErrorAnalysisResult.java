package io.errly.backend.domain;

import java.time.Instant;
import java.util.List;

public record ErrorAnalysisResult(
        ErrorAnalysisStatus status,
        String summary,
        String probableRootCause,
        List<String> alternativeHypotheses,
        List<String> observedEvidence,
        List<String> validationSteps,
        List<String> suggestedFix,
        String confidence,
        String model,
        Instant generatedAt
) {
    public ErrorAnalysisResult {
        alternativeHypotheses = alternativeHypotheses == null ? List.of() : List.copyOf(alternativeHypotheses);
        observedEvidence = observedEvidence == null ? List.of() : List.copyOf(observedEvidence);
        validationSteps = validationSteps == null ? List.of() : List.copyOf(validationSteps);
        suggestedFix = suggestedFix == null ? List.of() : List.copyOf(suggestedFix);
    }

    public static ErrorAnalysisResult completed(
            String summary,
            String probableRootCause,
            List<String> alternativeHypotheses,
            List<String> observedEvidence,
            List<String> validationSteps,
            List<String> suggestedFix,
            String confidence,
            String model,
            Instant generatedAt
    ) {
        return new ErrorAnalysisResult(
                ErrorAnalysisStatus.COMPLETED,
                summary,
                probableRootCause,
                alternativeHypotheses,
                observedEvidence,
                validationSteps,
                suggestedFix,
                confidence,
                model,
                generatedAt
        );
    }

    public static ErrorAnalysisResult failed() {
        return new ErrorAnalysisResult(
                ErrorAnalysisStatus.FAILED,
                null,
                null,
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                null,
                null,
                null
        );
    }

    public static ErrorAnalysisResult skipped() {
        return new ErrorAnalysisResult(
                ErrorAnalysisStatus.SKIPPED,
                null,
                null,
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                null,
                null,
                null
        );
    }
}

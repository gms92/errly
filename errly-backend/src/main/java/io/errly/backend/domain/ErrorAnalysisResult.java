package io.errly.backend.domain;

import java.time.Instant;

public record ErrorAnalysisResult(
        ErrorAnalysisStatus status,
        String category,
        String explanation,
        String investigationPrompt,
        String clientInputLikelyCause,
        String clientInputNextCheck,
        String model,
        Instant generatedAt
) {
    public static ErrorAnalysisResult completed(
            String category,
            String explanation,
            String investigationPrompt,
            String clientInputLikelyCause,
            String clientInputNextCheck,
            String model,
            Instant generatedAt
    ) {
        return new ErrorAnalysisResult(
                ErrorAnalysisStatus.COMPLETED,
                category,
                explanation,
                investigationPrompt,
                clientInputLikelyCause,
                clientInputNextCheck,
                model,
                generatedAt
        );
    }

    public static ErrorAnalysisResult failed() {
        return new ErrorAnalysisResult(
                ErrorAnalysisStatus.FAILED,
                null,
                null,
                null,
                null,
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
                null,
                null,
                null,
                null,
                null
        );
    }
}

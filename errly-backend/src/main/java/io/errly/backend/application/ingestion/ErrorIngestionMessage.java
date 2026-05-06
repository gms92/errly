package io.errly.backend.application.ingestion;

import io.errly.backend.application.usecase.ingestion.IngestErrorUseCase;
import io.errly.backend.boundaries.IngestErrorRequest;
import io.errly.backend.domain.Plan;

public record ErrorIngestionMessage(
        String projectId,
        String userId,
        Plan plan,
        IngestErrorRequest payload
) {

    public static ErrorIngestionMessage from(IngestErrorUseCase.Input input) {
        return new ErrorIngestionMessage(input.projectId(), input.userId(), input.plan(), input.payload());
    }

    public IngestErrorUseCase.Input toInput() {
        return new IngestErrorUseCase.Input(projectId, userId, plan, payload);
    }
}

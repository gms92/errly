package io.errly.backend.application.ingestion;

import io.errly.backend.application.usecase.ingestion.IngestErrorUseCase;
import io.errly.backend.application.usecase.trackedmethod.IngestTrackedMethodUseCase;

public interface IngestionCommandPublisher {

    void publishError(IngestErrorUseCase.Input input);

    void publishTrackedMethod(IngestTrackedMethodUseCase.Input input);
}

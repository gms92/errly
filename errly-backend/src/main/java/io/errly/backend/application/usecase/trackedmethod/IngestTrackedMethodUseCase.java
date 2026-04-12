package io.errly.backend.application.usecase.trackedmethod;

import io.errly.backend.boundaries.IngestTrackedMethodRequest;
import io.errly.backend.domain.Plan;
import io.errly.backend.domain.TrackedMethodDocument;
import org.springframework.stereotype.Component;

@Component
public class IngestTrackedMethodUseCase {

    public record Input(String projectId, String userId, Plan plan, IngestTrackedMethodRequest payload) {}
    public record Output(TrackedMethodDocument document) {}

    public Output execute(Input input) {
        throw new UnsupportedOperationException("Tracked method ingestion is not implemented yet.");
    }
}

package io.errly.backend.application.usecase.trackedmethod;

import io.errly.backend.boundaries.IngestTrackedMethodRequest;
import io.errly.backend.domain.Plan;
import io.errly.backend.domain.TrackedMethodDocument;

public interface IngestTrackedMethodUseCase {

    record Input(String projectId, String userId, Plan plan, IngestTrackedMethodRequest payload) {}
    record Output(TrackedMethodDocument document) {}

    Output execute(Input input);
}

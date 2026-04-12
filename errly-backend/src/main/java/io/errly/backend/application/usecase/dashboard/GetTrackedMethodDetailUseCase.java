package io.errly.backend.application.usecase.dashboard;

import io.errly.backend.domain.Project;
import io.errly.backend.domain.TrackedMethodDocument;
import io.errly.backend.domain.port.ProjectRepositoryPort;
import io.errly.backend.domain.port.TrackedMethodRepositoryPort;
import org.springframework.stereotype.Component;

@Component
public class GetTrackedMethodDetailUseCase {

    private final TrackedMethodRepositoryPort trackedMethodRepo;
    private final ProjectRepositoryPort projectRepo;

    public GetTrackedMethodDetailUseCase(TrackedMethodRepositoryPort trackedMethodRepo,
                                         ProjectRepositoryPort projectRepo) {
        this.trackedMethodRepo = trackedMethodRepo;
        this.projectRepo = projectRepo;
    }

    public record Input(String trackedMethodId, String userId) {}
    public record Output(TrackedMethodDocument trackedMethod) {}

    public Output execute(Input input) {
        TrackedMethodDocument trackedMethod = trackedMethodRepo.findById(input.trackedMethodId()).orElse(null);
        if (trackedMethod == null) {
            return new Output(null);
        }

        boolean ownsProject = projectRepo.findByUserId(input.userId())
                .stream()
                .map(Project::getId)
                .anyMatch(projectId -> projectId.equals(trackedMethod.getProjectId()));

        return new Output(ownsProject ? trackedMethod : null);
    }
}

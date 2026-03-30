package io.errly.backend.application.usecase.project;

import io.errly.backend.domain.Project;
import io.errly.backend.domain.port.ProjectRepositoryPort;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class ListUserProjectsUseCase {

    private final ProjectRepositoryPort projectRepository;

    public ListUserProjectsUseCase(ProjectRepositoryPort projectRepository) {
        this.projectRepository = projectRepository;
    }

    public record Input(String userId) {}
    public record Output(List<Project> projects) {}

    public Output execute(Input input) {
        return new Output(projectRepository.findByUserId(input.userId()));
    }
}

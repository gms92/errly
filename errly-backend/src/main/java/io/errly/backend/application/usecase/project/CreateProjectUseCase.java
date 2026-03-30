package io.errly.backend.application.usecase.project;

import io.errly.backend.domain.ApiKey;
import io.errly.backend.domain.Project;
import io.errly.backend.domain.User;
import io.errly.backend.domain.port.ApiKeyRepositoryPort;
import io.errly.backend.domain.port.PasswordEncoderPort;
import io.errly.backend.domain.port.ProjectRepositoryPort;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class CreateProjectUseCase {

    private final ProjectRepositoryPort projectRepository;
    private final ApiKeyRepositoryPort apiKeyRepository;
    private final PasswordEncoderPort encoder;

    public CreateProjectUseCase(ProjectRepositoryPort projectRepository,
                                ApiKeyRepositoryPort apiKeyRepository,
                                PasswordEncoderPort encoder) {
        this.projectRepository = projectRepository;
        this.apiKeyRepository = apiKeyRepository;
        this.encoder = encoder;
    }

    public record Input(User user, String name) {}
    public record Output(String projectId, String plainApiKey) {}

    public Output execute(Input input) {
        Project project = new Project();
        project.setName(input.name());
        project.setUser(input.user());
        Project saved = projectRepository.save(project);

        String plainKey = UUID.randomUUID().toString();
        String prefix = plainKey.substring(0, 8);

        ApiKey apiKey = new ApiKey();
        apiKey.setProject(saved);
        apiKey.setKeyPrefix(prefix);
        apiKey.setKeyHash(encoder.encode(plainKey));
        apiKeyRepository.save(apiKey);

        return new Output(saved.getId(), plainKey);
    }
}

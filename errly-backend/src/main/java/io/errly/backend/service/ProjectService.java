package io.errly.backend.service;

import io.errly.backend.domain.ApiKey;
import io.errly.backend.domain.Project;
import io.errly.backend.domain.User;
import io.errly.backend.repository.ApiKeyRepository;
import io.errly.backend.repository.ProjectRepository;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Service
public class ProjectService {

    private final ProjectRepository projectRepo;
    private final ApiKeyRepository apiKeyRepo;
    private final BCryptPasswordEncoder encoder;

    public ProjectService(ProjectRepository projectRepo, ApiKeyRepository apiKeyRepo, BCryptPasswordEncoder encoder) {
        this.projectRepo = projectRepo;
        this.apiKeyRepo = apiKeyRepo;
        this.encoder = encoder;
    }

    public String createProject(User user, String name) {
        Project project = new Project();
        project.setName(name);
        project.setUser(user);
        projectRepo.save(project);

        String plainKey = UUID.randomUUID().toString();
        String prefix = plainKey.substring(0, 8);

        ApiKey apiKey = new ApiKey();
        apiKey.setProject(project);
        apiKey.setKeyPrefix(prefix);
        apiKey.setKeyHash(encoder.encode(plainKey));
        apiKeyRepo.save(apiKey);

        return plainKey;
    }

    public List<Project> getProjectsForUser(String userId) {
        return projectRepo.findByUserId(userId);
    }
}

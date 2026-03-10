package io.errortracker.backend.service;

import io.errortracker.backend.domain.ApiKey;
import io.errortracker.backend.domain.Project;
import io.errortracker.backend.domain.User;
import io.errortracker.backend.repository.ApiKeyRepository;
import io.errortracker.backend.repository.ProjectRepository;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ProjectServiceTest {

    ProjectRepository projectRepo = mock(ProjectRepository.class);
    ApiKeyRepository apiKeyRepo = mock(ApiKeyRepository.class);
    BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
    ProjectService service = new ProjectService(projectRepo, apiKeyRepo, encoder);

    @Test
    void createsProjectAndReturnsPlainApiKey() {
        User user = new User();
        when(projectRepo.save(any())).thenAnswer(i -> i.getArgument(0));
        when(apiKeyRepo.save(any())).thenAnswer(i -> i.getArgument(0));

        String plainKey = service.createProject(user, "My App");

        assertThat(plainKey).isNotEmpty();
        assertThat(plainKey).hasSize(36); // UUID format
    }

    @Test
    void savesProjectWithCorrectUserAndName() {
        User user = new User();
        when(projectRepo.save(any())).thenAnswer(i -> i.getArgument(0));
        when(apiKeyRepo.save(any())).thenAnswer(i -> i.getArgument(0));

        service.createProject(user, "My App");

        org.mockito.ArgumentCaptor<Project> captor = org.mockito.ArgumentCaptor.forClass(Project.class);
        verify(projectRepo).save(captor.capture());
        assertThat(captor.getValue().getName()).isEqualTo("My App");
        assertThat(captor.getValue().getUser()).isEqualTo(user);
    }

    @Test
    void storesHashedApiKey() {
        User user = new User();
        when(projectRepo.save(any())).thenAnswer(i -> i.getArgument(0));
        when(apiKeyRepo.save(any())).thenAnswer(i -> i.getArgument(0));

        String plainKey = service.createProject(user, "Test Project");

        org.mockito.ArgumentCaptor<ApiKey> captor = org.mockito.ArgumentCaptor.forClass(ApiKey.class);
        verify(apiKeyRepo).save(captor.capture());
        assertThat(encoder.matches(plainKey, captor.getValue().getKeyHash())).isTrue();
        assertThat(captor.getValue().getKeyPrefix()).isEqualTo(plainKey.substring(0, 8));
    }

    @Test
    void returnsProjectsForUser() {
        Project p = new Project();
        when(projectRepo.findByUserId("user-1")).thenReturn(List.of(p));

        List<Project> result = service.getProjectsForUser("user-1");

        assertThat(result).hasSize(1);
    }
}

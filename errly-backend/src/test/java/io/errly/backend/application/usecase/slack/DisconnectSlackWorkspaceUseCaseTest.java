package io.errly.backend.application.usecase.slack;

import io.errly.backend.domain.User;
import io.errly.backend.domain.Project;
import io.errly.backend.domain.port.ProjectRepositoryPort;
import io.errly.backend.domain.port.SlackWorkspaceConnectionRepositoryPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DisconnectSlackWorkspaceUseCaseTest {

    UserRepositoryPort userRepo;
    SlackWorkspaceConnectionRepositoryPort repo;
    ProjectRepositoryPort projectRepository;
    DisconnectSlackWorkspaceUseCase useCase;

    @BeforeEach
    void setUp() {
        userRepo = mock(UserRepositoryPort.class);
        repo = mock(SlackWorkspaceConnectionRepositoryPort.class);
        projectRepository = mock(ProjectRepositoryPort.class);
        useCase = new DisconnectSlackWorkspaceUseCase(userRepo, repo, projectRepository);
    }

    @Test
    void deletesWorkspaceConnectionForAuthenticatedUser() {
        when(userRepo.findByEmail("user@example.com")).thenReturn(Optional.of(user("user-1")));

        useCase.execute(new DisconnectSlackWorkspaceUseCase.Input("user@example.com"));

        verify(repo).deleteByUserId("user-1");
    }

    @Test
    void clearsSlackChannelConfigurationFromOwnedProjects() {
        when(userRepo.findByEmail("user@example.com")).thenReturn(Optional.of(user("user-1")));
        Project project = project("proj-1", "user-1");
        project.setSlackAlertsEnabled(true);
        project.setSlackChannelId("C123");
        project.setSlackChannelName("backend-alerts");
        when(projectRepository.findByUserId("user-1")).thenReturn(List.of(project));

        useCase.execute(new DisconnectSlackWorkspaceUseCase.Input("user@example.com"));

        verify(projectRepository).save(argThat(saved ->
                "proj-1".equals(saved.getId())
                        && !saved.isSlackAlertsEnabled()
                        && saved.getSlackChannelId() == null
                        && saved.getSlackChannelName() == null
        ));
    }

    private User user(String id) {
        User user = new User();
        user.setEmail(id + "@example.com");
        try {
            var field = User.class.getDeclaredField("id");
            field.setAccessible(true);
            field.set(user, id);
            return user;
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private Project project(String id, String userId) {
        Project project = new Project();
        ReflectionTestUtils.setField(project, "id", id);
        project.setName("Checkout API");
        project.setUser(user(userId));
        return project;
    }
}

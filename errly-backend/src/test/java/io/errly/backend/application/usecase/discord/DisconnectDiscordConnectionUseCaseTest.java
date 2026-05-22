package io.errly.backend.application.usecase.discord;

import io.errly.backend.domain.DiscordConnection;
import io.errly.backend.domain.Project;
import io.errly.backend.domain.User;
import io.errly.backend.domain.port.ProjectRepositoryPort;
import io.errly.backend.domain.port.DiscordConnectionRepositoryPort;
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

class DisconnectDiscordConnectionUseCaseTest {

    UserRepositoryPort userRepo;
    DiscordConnectionRepositoryPort repo;
    ProjectRepositoryPort projectRepository;
    DisconnectDiscordConnectionUseCase useCase;

    @BeforeEach
    void setUp() {
        userRepo = mock(UserRepositoryPort.class);
        repo = mock(DiscordConnectionRepositoryPort.class);
        projectRepository = mock(ProjectRepositoryPort.class);
        useCase = new DisconnectDiscordConnectionUseCase(userRepo, repo, projectRepository);
    }

    @Test
    void disconnectsStoredDiscordConnection() {
        when(userRepo.findByEmail("user@example.com")).thenReturn(Optional.of(user("user-1")));
        DiscordConnection connection = new DiscordConnection();
        connection.setUserId("user-1");
        when(repo.findByUserId("user-1")).thenReturn(Optional.of(connection));

        useCase.execute(new DisconnectDiscordConnectionUseCase.Input("user@example.com"));

        verify(repo).delete(connection);
    }

    @Test
    void clearsDiscordConfigurationFromOwnedProjects() {
        when(userRepo.findByEmail("user@example.com")).thenReturn(Optional.of(user("user-1")));
        DiscordConnection connection = new DiscordConnection();
        connection.setUserId("user-1");
        when(repo.findByUserId("user-1")).thenReturn(Optional.of(connection));

        Project project = project("proj-1", "user-1");
        project.setDiscordAlertsEnabled(true);
        project.setDiscordGuildId("G123");
        project.setDiscordGuildName("Errly Guild");
        project.setDiscordChannelId("D456");
        project.setDiscordChannelName("prod-errors");
        when(projectRepository.findByUserId("user-1")).thenReturn(List.of(project));

        useCase.execute(new DisconnectDiscordConnectionUseCase.Input("user@example.com"));

        verify(projectRepository).save(argThat(saved ->
                "proj-1".equals(saved.getId())
                        && !saved.isDiscordAlertsEnabled()
                        && saved.getDiscordGuildId() == null
                        && saved.getDiscordGuildName() == null
                        && saved.getDiscordChannelId() == null
                        && saved.getDiscordChannelName() == null
        ));
    }

    private User user(String id) {
        User user = new User();
        user.setEmail("user@example.com");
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

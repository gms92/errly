package io.errly.backend.application.usecase.telegram;

import io.errly.backend.domain.Project;
import io.errly.backend.domain.User;
import io.errly.backend.domain.port.ProjectRepositoryPort;
import io.errly.backend.domain.port.TelegramConnectionRepositoryPort;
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

class DisconnectTelegramConnectionUseCaseTest {

    UserRepositoryPort userRepo;
    TelegramConnectionRepositoryPort repo;
    ProjectRepositoryPort projectRepository;
    DisconnectTelegramConnectionUseCase useCase;

    @BeforeEach
    void setUp() {
        userRepo = mock(UserRepositoryPort.class);
        repo = mock(TelegramConnectionRepositoryPort.class);
        projectRepository = mock(ProjectRepositoryPort.class);
        useCase = new DisconnectTelegramConnectionUseCase(userRepo, repo, projectRepository);
    }

    @Test
    void disconnectsStoredTelegramConnection() {
        when(userRepo.findByEmail("user@example.com")).thenReturn(Optional.of(user("user-1")));

        useCase.execute(new DisconnectTelegramConnectionUseCase.Input("user@example.com"));

        verify(repo).deleteByUserId("user-1");
    }

    @Test
    void clearsTelegramConfigurationFromOwnedProjects() {
        when(userRepo.findByEmail("user@example.com")).thenReturn(Optional.of(user("user-1")));
        Project project = project("proj-1", "user-1");
        project.setTelegramAlertsEnabled(true);
        project.setTelegramChatId("chat-1");
        project.setTelegramChatTitle("Backend Alerts");
        project.setTelegramChatType("group");
        when(projectRepository.findByUserId("user-1")).thenReturn(List.of(project));

        useCase.execute(new DisconnectTelegramConnectionUseCase.Input("user@example.com"));

        verify(projectRepository).save(argThat(saved ->
                "proj-1".equals(saved.getId())
                        && !saved.isTelegramAlertsEnabled()
                        && saved.getTelegramChatId() == null
                        && saved.getTelegramChatTitle() == null
                        && saved.getTelegramChatType() == null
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

package io.errly.backend.application.usecase.project;

import io.errly.backend.domain.Project;
import io.errly.backend.domain.User;
import io.errly.backend.domain.port.ProjectRepositoryPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

class UpdateAlertSettingsUseCaseTest {

    ProjectRepositoryPort projectRepo;
    UpdateAlertSettingsUseCase useCase;

    // helper to create a User with a known id using reflection
    private User userWithId(String id) {
        User u = new User();
        u.setEmail(id + "@test.com");
        try {
            var field = User.class.getDeclaredField("id");
            field.setAccessible(true);
            field.set(u, id);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        return u;
    }

    @BeforeEach
    void setUp() {
        projectRepo = mock(ProjectRepositoryPort.class);
        useCase = new UpdateAlertSettingsUseCase(projectRepo);
        when(projectRepo.save(any())).thenAnswer(i -> i.getArgument(0));
    }

    @Test
    void updatesAlertSettingsWhenOwner() {
        User owner = userWithId("user-1");
        Project project = new Project();
        project.setUser(owner);
        when(projectRepo.findById("proj-1")).thenReturn(Optional.of(project));

        useCase.execute(new UpdateAlertSettingsUseCase.Input(
                "proj-1", "user-1", true, true, List.of("alert@test.com")
        ));

        verify(projectRepo).save(argThat(p ->
                p.isAlertEmailsEnabled()
                        && p.isTrackedMethodAlertEmailsEnabled()
                        && p.getAlertEmails().contains("alert@test.com")
        ));
    }

    @Test
    void throws403WhenNotOwner() {
        User owner = userWithId("user-2");
        Project project = new Project();
        project.setUser(owner);
        when(projectRepo.findById("proj-1")).thenReturn(Optional.of(project));

        assertThatThrownBy(() -> useCase.execute(new UpdateAlertSettingsUseCase.Input(
                "proj-1", "user-1", true, false, List.of()
        ))).isInstanceOf(SecurityException.class);
    }

    @Test
    void throws404WhenProjectNotFound() {
        when(projectRepo.findById("proj-1")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> useCase.execute(new UpdateAlertSettingsUseCase.Input(
                "proj-1", "user-1", true, false, List.of()
        ))).isInstanceOf(IllegalArgumentException.class);
    }
}

package io.errly.backend.application.usecase.dashboard;

import io.errly.backend.domain.Project;
import io.errly.backend.domain.TrackedMethodDocument;
import io.errly.backend.domain.User;
import io.errly.backend.domain.port.ProjectRepositoryPort;
import io.errly.backend.domain.port.TrackedMethodRepositoryPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GetTrackedMethodDetailUseCaseTest {

    TrackedMethodRepositoryPort trackedMethodRepo;
    ProjectRepositoryPort projectRepo;
    GetTrackedMethodDetailUseCase useCase;

    @BeforeEach
    void setUp() {
        trackedMethodRepo = mock(TrackedMethodRepositoryPort.class);
        projectRepo = mock(ProjectRepositoryPort.class);
        useCase = new GetTrackedMethodDetailUseCase(trackedMethodRepo, projectRepo);
    }

    private User userWithId(String id) throws Exception {
        User user = new User();
        Field f = User.class.getDeclaredField("id");
        f.setAccessible(true);
        f.set(user, id);
        return user;
    }

    private Project projectWithId(String id, User user) throws Exception {
        Project project = new Project();
        Field f = Project.class.getDeclaredField("id");
        f.setAccessible(true);
        f.set(project, id);
        project.setUser(user);
        return project;
    }

    @Test
    void returnsTrackedMethodWhenUserOwnsProject() throws Exception {
        User user = userWithId("user-1");
        Project project = projectWithId("proj-1", user);
        TrackedMethodDocument doc = new TrackedMethodDocument();
        doc.setProjectId("proj-1");

        when(trackedMethodRepo.findById("tm-1")).thenReturn(Optional.of(doc));
        when(projectRepo.findByUserId("user-1")).thenReturn(List.of(project));

        GetTrackedMethodDetailUseCase.Output output = useCase.execute(new GetTrackedMethodDetailUseCase.Input("tm-1", "user-1"));

        assertThat(output.trackedMethod()).isEqualTo(doc);
    }

    @Test
    void returnsNullWhenUserDoesNotOwnProject() {
        TrackedMethodDocument doc = new TrackedMethodDocument();
        doc.setProjectId("proj-other");

        when(trackedMethodRepo.findById("tm-1")).thenReturn(Optional.of(doc));
        when(projectRepo.findByUserId("user-1")).thenReturn(List.of());

        GetTrackedMethodDetailUseCase.Output output = useCase.execute(new GetTrackedMethodDetailUseCase.Input("tm-1", "user-1"));

        assertThat(output.trackedMethod()).isNull();
    }

    @Test
    void returnsNullWhenTrackedMethodNotFound() {
        when(trackedMethodRepo.findById("tm-404")).thenReturn(Optional.empty());
        when(projectRepo.findByUserId("user-1")).thenReturn(List.of());

        GetTrackedMethodDetailUseCase.Output output = useCase.execute(new GetTrackedMethodDetailUseCase.Input("tm-404", "user-1"));

        assertThat(output.trackedMethod()).isNull();
    }
}

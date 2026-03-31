package io.errly.backend.application.usecase.dashboard;

import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.Project;
import io.errly.backend.domain.User;
import io.errly.backend.domain.port.ErrorDocumentRepositoryPort;
import io.errly.backend.domain.port.ProjectRepositoryPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GetErrorDetailUseCaseTest {

    ErrorDocumentRepositoryPort errorRepo;
    ProjectRepositoryPort projectRepo;
    GetErrorDetailUseCase useCase;

    @BeforeEach
    void setUp() {
        errorRepo = mock(ErrorDocumentRepositoryPort.class);
        projectRepo = mock(ProjectRepositoryPort.class);
        useCase = new GetErrorDetailUseCase(errorRepo, projectRepo);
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
    void returnsErrorWhenUserOwnsProject() throws Exception {
        User user = userWithId("user-1");
        Project project = projectWithId("proj-1", user);
        ErrorDocument doc = new ErrorDocument(); doc.setProjectId("proj-1");

        when(errorRepo.findById("err-1")).thenReturn(Optional.of(doc));
        when(projectRepo.findByUserId("user-1")).thenReturn(List.of(project));

        GetErrorDetailUseCase.Output output = useCase.execute(new GetErrorDetailUseCase.Input("err-1", "user-1"));

        assertThat(output.error()).isEqualTo(doc);
    }

    @Test
    void returnsNullWhenUserDoesNotOwnProject() throws Exception {
        ErrorDocument doc = new ErrorDocument(); doc.setProjectId("proj-other");

        when(errorRepo.findById("err-1")).thenReturn(Optional.of(doc));
        when(projectRepo.findByUserId("user-1")).thenReturn(List.of());

        GetErrorDetailUseCase.Output output = useCase.execute(new GetErrorDetailUseCase.Input("err-1", "user-1"));

        assertThat(output.error()).isNull();
    }

    @Test
    void returnsNullWhenErrorNotFound() {
        when(errorRepo.findById("err-999")).thenReturn(Optional.empty());
        when(projectRepo.findByUserId("user-1")).thenReturn(List.of());

        GetErrorDetailUseCase.Output output = useCase.execute(new GetErrorDetailUseCase.Input("err-999", "user-1"));

        assertThat(output.error()).isNull();
    }
}

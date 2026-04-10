package io.errly.backend.application.usecase.project;

import io.errly.backend.domain.Project;
import io.errly.backend.domain.User;
import io.errly.backend.domain.port.ApiKeyRepositoryPort;
import io.errly.backend.domain.port.ErrorDocumentRepositoryPort;
import io.errly.backend.domain.port.ProjectRepositoryPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class DeleteProjectUseCaseTest {

    ProjectRepositoryPort projectRepo;
    ApiKeyRepositoryPort apiKeyRepo;
    ErrorDocumentRepositoryPort errorRepo;
    DeleteProjectUseCase useCase;

    @BeforeEach
    void setUp() {
        projectRepo = mock(ProjectRepositoryPort.class);
        apiKeyRepo = mock(ApiKeyRepositoryPort.class);
        errorRepo = mock(ErrorDocumentRepositoryPort.class);
        useCase = new DeleteProjectUseCase(projectRepo, apiKeyRepo, errorRepo);
    }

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

    private Project projectOwnedBy(String userId) {
        Project p = new Project();
        p.setUser(userWithId(userId));
        return p;
    }

    @Test
    void deletes_api_keys_errors_and_project() {
        when(projectRepo.findById("p1")).thenReturn(Optional.of(projectOwnedBy("u1")));

        useCase.execute(new DeleteProjectUseCase.Input("p1", "u1"));

        verify(apiKeyRepo).deleteByProjectId("p1");
        verify(errorRepo).deleteByProjectId("p1");
        verify(projectRepo).deleteById("p1");
    }

    @Test
    void throws_when_project_not_found() {
        when(projectRepo.findById("p1")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> useCase.execute(new DeleteProjectUseCase.Input("p1", "u1")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void throws_when_user_does_not_own_project() {
        when(projectRepo.findById("p1")).thenReturn(Optional.of(projectOwnedBy("owner")));

        assertThatThrownBy(() -> useCase.execute(new DeleteProjectUseCase.Input("p1", "other-user")))
                .isInstanceOf(SecurityException.class);

        verify(projectRepo, never()).deleteById(any());
    }
}

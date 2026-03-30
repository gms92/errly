package io.errly.backend.application.usecase.project;

import io.errly.backend.domain.Project;
import io.errly.backend.domain.User;
import io.errly.backend.domain.port.ProjectRepositoryPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class ListUserProjectsUseCaseTest {

    ProjectRepositoryPort projectRepo;
    ListUserProjectsUseCase useCase;

    @BeforeEach
    void setUp() {
        projectRepo = mock(ProjectRepositoryPort.class);
        useCase = new ListUserProjectsUseCase(projectRepo);
    }

    @Test
    void returnsProjectsForUser() {
        User user = new User();
        user.setEmail("a@b.com");
        Project p = new Project();
        p.setUser(user);
        p.setName("Test");
        when(projectRepo.findByUserId("user-1")).thenReturn(List.of(p));

        var output = useCase.execute(new ListUserProjectsUseCase.Input("user-1"));

        assertThat(output.projects()).hasSize(1);
    }
}

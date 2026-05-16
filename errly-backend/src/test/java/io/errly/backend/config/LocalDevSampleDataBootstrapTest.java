package io.errly.backend.config;

import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.Project;
import io.errly.backend.domain.User;
import io.errly.backend.domain.port.ErrorDocumentRepositoryPort;
import io.errly.backend.domain.port.ProjectRepositoryPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class LocalDevSampleDataBootstrapTest {

    @Test
    void seedsProjectsAndErrorsForLocalDevUser() {
        UserRepositoryPort userRepository = mock(UserRepositoryPort.class);
        ProjectRepositoryPort projectRepository = mock(ProjectRepositoryPort.class);
        ErrorDocumentRepositoryPort errorRepository = mock(ErrorDocumentRepositoryPort.class);
        LocalDevSampleDataBootstrap bootstrap = new LocalDevSampleDataBootstrap(
                new LocalDevAuthProperties(true, "localdev@errly.local", "secret123"),
                userRepository,
                projectRepository,
                errorRepository
        );

        User user = new User();
        ReflectionTestUtils.setField(user, "id", "user-1");
        user.setEmail("localdev@errly.local");

        List<Project> savedProjects = new ArrayList<>();
        when(userRepository.findByEmail("localdev@errly.local")).thenReturn(Optional.of(user));
        when(projectRepository.findByUserId("user-1")).thenReturn(List.of());
        when(projectRepository.save(any(Project.class))).thenAnswer(invocation -> {
            Project project = invocation.getArgument(0);
            ReflectionTestUtils.setField(project, "id", "project-" + (savedProjects.size() + 1));
            savedProjects.add(project);
            return project;
        });
        when(errorRepository.findById(any())).thenReturn(Optional.empty());

        bootstrap.run(new DefaultApplicationArguments(new String[0]));

        verify(projectRepository, times(4)).save(any(Project.class));
        verify(errorRepository, times(10)).save(any(ErrorDocument.class));
    }

    @Test
    void doesNothingWhenLocalDevAuthIsDisabled() {
        UserRepositoryPort userRepository = mock(UserRepositoryPort.class);
        ProjectRepositoryPort projectRepository = mock(ProjectRepositoryPort.class);
        ErrorDocumentRepositoryPort errorRepository = mock(ErrorDocumentRepositoryPort.class);
        LocalDevSampleDataBootstrap bootstrap = new LocalDevSampleDataBootstrap(
                new LocalDevAuthProperties(false, "localdev@errly.local", "secret123"),
                userRepository,
                projectRepository,
                errorRepository
        );

        bootstrap.run(new DefaultApplicationArguments(new String[0]));

        verify(userRepository, never()).findByEmail(any());
        verify(projectRepository, never()).save(any());
        verify(errorRepository, never()).save(any());
    }
}

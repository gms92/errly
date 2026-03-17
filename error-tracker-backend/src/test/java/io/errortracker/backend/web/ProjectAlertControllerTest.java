package io.errortracker.backend.web;

import io.errortracker.backend.domain.Project;
import io.errortracker.backend.domain.User;
import io.errortracker.backend.repository.ProjectRepository;
import io.errortracker.backend.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.assertj.core.api.Assertions.assertThat;

class ProjectAlertControllerTest {

    ProjectRepository projectRepo = mock(ProjectRepository.class);
    UserRepository userRepo = mock(UserRepository.class);
    ProjectAlertController controller = new ProjectAlertController(projectRepo, userRepo);

    @Test
    void updatesAlertSettingsWhenOwner() {
        User user = new User();
        user.setEmail("owner@example.com");

        Project project = new Project();
        project.setUser(user);

        when(userRepo.findByEmail("owner@example.com")).thenReturn(Optional.of(user));
        when(projectRepo.findById("proj-1")).thenReturn(Optional.of(project));
        when(projectRepo.save(any())).thenAnswer(i -> i.getArgument(0));

        UserDetails userDetails = mock(UserDetails.class);
        when(userDetails.getUsername()).thenReturn("owner@example.com");

        UpdateAlertSettingsRequest req = new UpdateAlertSettingsRequest();
        req.setAlertEmailsEnabled(true);
        req.setAlertEmails(List.of("a@b.com"));

        var response = controller.updateAlertSettings("proj-1", req, userDetails);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        verify(projectRepo).save(project);
        assertThat(project.isAlertEmailsEnabled()).isTrue();
    }

    @Test
    void returns403WhenNotOwner() {
        User owner = new User();
        owner.setEmail("owner@example.com");

        User other = new User();
        other.setEmail("other@example.com");

        Project project = new Project();
        project.setUser(owner);

        when(userRepo.findByEmail("other@example.com")).thenReturn(Optional.of(other));
        when(projectRepo.findById("proj-1")).thenReturn(Optional.of(project));

        UserDetails userDetails = mock(UserDetails.class);
        when(userDetails.getUsername()).thenReturn("other@example.com");

        UpdateAlertSettingsRequest req = new UpdateAlertSettingsRequest();
        req.setAlertEmailsEnabled(true);
        req.setAlertEmails(List.of("x@y.com"));

        var response = controller.updateAlertSettings("proj-1", req, userDetails);

        assertThat(response.getStatusCode().value()).isEqualTo(403);
        verify(projectRepo, never()).save(any());
    }
}

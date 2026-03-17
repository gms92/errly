package io.errortracker.backend.web;

import io.errortracker.backend.domain.Project;
import io.errortracker.backend.domain.User;
import io.errortracker.backend.repository.ProjectRepository;
import io.errortracker.backend.repository.UserRepository;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/projects")
public class ProjectAlertController {

    private final ProjectRepository projectRepo;
    private final UserRepository userRepo;

    public ProjectAlertController(ProjectRepository projectRepo, UserRepository userRepo) {
        this.projectRepo = projectRepo;
        this.userRepo = userRepo;
    }

    @PatchMapping("/{id}/alerts")
    public ResponseEntity<Void> updateAlertSettings(
            @PathVariable String id,
            @RequestBody @Valid UpdateAlertSettingsRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {

        User currentUser = userRepo.findByEmail(userDetails.getUsername()).orElseThrow();
        Project project = projectRepo.findById(id).orElse(null);

        if (project == null) return ResponseEntity.notFound().build();
        if (!project.getUser().getEmail().equals(currentUser.getEmail())) {
            return ResponseEntity.status(403).build();
        }

        project.setAlertEmailsEnabled(request.isAlertEmailsEnabled());
        project.setAlertEmails(request.getAlertEmails() != null ? request.getAlertEmails() : List.of());
        projectRepo.save(project);

        return ResponseEntity.ok().build();
    }
}

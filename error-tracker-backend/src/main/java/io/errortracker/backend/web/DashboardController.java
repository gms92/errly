package io.errortracker.backend.web;

import io.errortracker.backend.domain.ErrorDocument;
import io.errortracker.backend.domain.Project;
import io.errortracker.backend.repository.ErrorDocumentRepository;
import io.errortracker.backend.service.ProjectService;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Controller
public class DashboardController {

    private final ProjectService projectService;
    private final ErrorDocumentRepository errorRepo;

    public DashboardController(ProjectService projectService, ErrorDocumentRepository errorRepo) {
        this.projectService = projectService;
        this.errorRepo = errorRepo;
    }

    @GetMapping("/dashboard")
    public String dashboard(HttpSession session, Model model,
                            @RequestParam(required = false) String projectId) {
        String userId = (String) session.getAttribute("userId");
        if (userId == null) return "redirect:/auth/login";

        List<Project> projects = projectService.getProjectsForUser(userId);
        model.addAttribute("projects", projects);

        String activeProjectId = projectId;
        if (activeProjectId == null && !projects.isEmpty()) {
            activeProjectId = projects.get(0).getId();
        }

        if (activeProjectId != null) {
            List<ErrorDocument> errors = errorRepo.findByProjectIdOrderByLastSeenAtDesc(activeProjectId);
            model.addAttribute("errors", errors);
            model.addAttribute("selectedProjectId", activeProjectId);
        }

        return "dashboard";
    }

    @GetMapping("/errors/{id}")
    public String errorDetail(@PathVariable String id, HttpSession session, Model model) {
        String userId = (String) session.getAttribute("userId");
        if (userId == null) return "redirect:/auth/login";

        errorRepo.findById(id).ifPresent(error -> model.addAttribute("error", error));
        return "error-detail";
    }
}

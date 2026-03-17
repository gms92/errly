package io.errortracker.backend.web;

import io.errortracker.backend.repository.UserRepository;
import io.errortracker.backend.service.ProjectService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
@RequestMapping("/projects")
public class ProjectController {

    private final ProjectService projectService;
    private final UserRepository userRepo;

    public ProjectController(ProjectService projectService, UserRepository userRepo) {
        this.projectService = projectService;
        this.userRepo = userRepo;
    }

    @GetMapping("/new")
    public String newProjectPage() {
        return "project/new";
    }

    @PostMapping
    public String createProject(@RequestParam String name,
                                @AuthenticationPrincipal UserDetails userDetails,
                                Model model) {
        var user = userRepo.findByEmail(userDetails.getUsername()).orElseThrow();
        String plainKey = projectService.createProject(user, name);
        model.addAttribute("apiKey", plainKey);
        model.addAttribute("projectName", name);
        return "project/created";
    }

    @GetMapping("/{id}/settings")
    public String settingsPage(@PathVariable String id,
                               @AuthenticationPrincipal UserDetails userDetails,
                               Model model) {
        var user = userRepo.findByEmail(userDetails.getUsername()).orElseThrow();
        var project = projectService.getProjectsForUser(user.getId())
            .stream().filter(p -> p.getId().equals(id)).findFirst().orElse(null);
        if (project == null) return "redirect:/dashboard";
        model.addAttribute("project", project);
        return "project/settings";
    }
}

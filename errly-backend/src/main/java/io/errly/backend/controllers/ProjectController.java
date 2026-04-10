package io.errly.backend.controllers;

import io.errly.backend.application.usecase.project.CreateProjectUseCase;
import io.errly.backend.application.usecase.project.DeleteProjectUseCase;
import io.errly.backend.application.usecase.project.ListUserProjectsUseCase;
import io.errly.backend.domain.User;
import io.errly.backend.domain.port.UserRepositoryPort;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
@RequestMapping("/projects")
public class ProjectController {

    private final CreateProjectUseCase createProjectUseCase;
    private final ListUserProjectsUseCase listProjectsUseCase;
    private final DeleteProjectUseCase deleteProjectUseCase;
    private final UserRepositoryPort userRepo;

    public ProjectController(CreateProjectUseCase createProjectUseCase,
                             ListUserProjectsUseCase listProjectsUseCase,
                             DeleteProjectUseCase deleteProjectUseCase,
                             UserRepositoryPort userRepo) {
        this.createProjectUseCase = createProjectUseCase;
        this.listProjectsUseCase = listProjectsUseCase;
        this.deleteProjectUseCase = deleteProjectUseCase;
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
        User user = userRepo.findByEmail(userDetails.getUsername()).orElseThrow();
        var output = createProjectUseCase.execute(new CreateProjectUseCase.Input(user, name));
        model.addAttribute("apiKey", output.plainApiKey());
        model.addAttribute("projectName", name);
        return "project/created";
    }

    @PostMapping("/{id}/delete")
    public String deleteProject(@PathVariable String id,
                                @AuthenticationPrincipal UserDetails userDetails) {
        User user = userRepo.findByEmail(userDetails.getUsername()).orElseThrow();
        deleteProjectUseCase.execute(new DeleteProjectUseCase.Input(id, user.getId()));
        return "redirect:/dashboard";
    }

    @GetMapping("/{id}/settings")
    public String settingsPage(@PathVariable String id,
                               @AuthenticationPrincipal UserDetails userDetails,
                               Model model) {
        User user = userRepo.findByEmail(userDetails.getUsername()).orElseThrow();
        var output = listProjectsUseCase.execute(new ListUserProjectsUseCase.Input(user.getId()));
        var project = output.projects().stream().filter(p -> p.getId().equals(id)).findFirst().orElse(null);
        if (project == null) return "redirect:/dashboard";
        model.addAttribute("project", project);
        return "project/settings";
    }
}

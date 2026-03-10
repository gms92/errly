package io.errortracker.backend.web;

import io.errortracker.backend.domain.User;
import io.errortracker.backend.repository.UserRepository;
import io.errortracker.backend.service.ProjectService;
import jakarta.servlet.http.HttpSession;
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
    public String newProjectPage(HttpSession session) {
        if (session.getAttribute("userId") == null) return "redirect:/auth/login";
        return "project/new";
    }

    @PostMapping
    public String createProject(@RequestParam String name, HttpSession session, Model model) {
        String userId = (String) session.getAttribute("userId");
        if (userId == null) return "redirect:/auth/login";
        User user = userRepo.findById(userId).orElseThrow();
        String plainKey = projectService.createProject(user, name);
        model.addAttribute("apiKey", plainKey);
        model.addAttribute("projectName", name);
        return "project/created";
    }
}

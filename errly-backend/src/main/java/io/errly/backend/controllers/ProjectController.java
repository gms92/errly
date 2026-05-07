package io.errly.backend.controllers;

import io.errly.backend.application.usecase.project.CreateProjectUseCase;
import io.errly.backend.application.usecase.project.DeleteProjectUseCase;
import io.errly.backend.application.usecase.project.ListUserProjectsUseCase;
import io.errly.backend.application.usecase.discord.GetDiscordConnectionSummaryUseCase;
import io.errly.backend.application.usecase.slack.GetSlackWorkspaceSummaryUseCase;
import io.errly.backend.domain.Plan;
import io.errly.backend.domain.Subscription;
import io.errly.backend.domain.User;
import io.errly.backend.domain.port.SubscriptionRepositoryPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;

@Controller
@RequestMapping("/projects")
public class ProjectController {

    private final CreateProjectUseCase createProjectUseCase;
    private final ListUserProjectsUseCase listProjectsUseCase;
    private final DeleteProjectUseCase deleteProjectUseCase;
    private final UserRepositoryPort userRepo;
    private final SubscriptionRepositoryPort subscriptionRepo;
    private final GetSlackWorkspaceSummaryUseCase getSlackWorkspaceSummaryUseCase;
    private final GetDiscordConnectionSummaryUseCase getDiscordConnectionSummaryUseCase;

    public ProjectController(CreateProjectUseCase createProjectUseCase,
                             ListUserProjectsUseCase listProjectsUseCase,
                             DeleteProjectUseCase deleteProjectUseCase,
                             UserRepositoryPort userRepo,
                             SubscriptionRepositoryPort subscriptionRepo,
                             GetSlackWorkspaceSummaryUseCase getSlackWorkspaceSummaryUseCase,
                             GetDiscordConnectionSummaryUseCase getDiscordConnectionSummaryUseCase) {
        this.createProjectUseCase = createProjectUseCase;
        this.listProjectsUseCase = listProjectsUseCase;
        this.deleteProjectUseCase = deleteProjectUseCase;
        this.userRepo = userRepo;
        this.subscriptionRepo = subscriptionRepo;
        this.getSlackWorkspaceSummaryUseCase = getSlackWorkspaceSummaryUseCase;
        this.getDiscordConnectionSummaryUseCase = getDiscordConnectionSummaryUseCase;
    }

    @GetMapping("/new")
    public String newProjectPage() {
        return "project/new";
    }

    @PostMapping
    public String createProject(@RequestParam String name,
                                Principal principal,
                                Model model) {
        User user = userRepo.findByEmail(principal.getName()).orElseThrow();
        CreateProjectUseCase.Output output;
        try {
            output = createProjectUseCase.execute(new CreateProjectUseCase.Input(user, name));
        } catch (IllegalStateException e) {
            model.addAttribute("error", e.getMessage());
            model.addAttribute("projectName", name);
            return "project/new";
        }
        model.addAttribute("apiKey", output.plainApiKey());
        model.addAttribute("projectName", name);
        return "project/created";
    }

    @PostMapping("/{id}/delete")
    public String deleteProject(@PathVariable String id,
                                Principal principal) {
        User user = userRepo.findByEmail(principal.getName()).orElseThrow();
        deleteProjectUseCase.execute(new DeleteProjectUseCase.Input(id, user.getId()));
        return "redirect:/dashboard";
    }

    @GetMapping("/{id}/settings")
    public String settingsPage(@PathVariable String id,
                               Principal principal,
                               Model model) {
        User user = userRepo.findByEmail(principal.getName()).orElseThrow();
        var output = listProjectsUseCase.execute(new ListUserProjectsUseCase.Input(user.getId()));
        var project = output.projects().stream().filter(p -> p.getId().equals(id)).findFirst().orElse(null);
        if (project == null) return "redirect:/dashboard";
        Subscription subscription = subscriptionRepo.findByUserId(user.getId()).orElse(null);
        Plan plan = subscription != null ? subscription.getPlan() : Plan.FREE;
        GetSlackWorkspaceSummaryUseCase.Output slackWorkspace = getSlackWorkspaceSummaryUseCase.execute(
                new GetSlackWorkspaceSummaryUseCase.Input(principal.getName())
        );
        GetDiscordConnectionSummaryUseCase.Output discordConnection = getDiscordConnectionSummaryUseCase.execute(
                new GetDiscordConnectionSummaryUseCase.Input(principal.getName())
        );
        model.addAttribute("project", project);
        model.addAttribute("plan", plan);
        model.addAttribute("slackWorkspace", slackWorkspace);
        model.addAttribute("discordConnection", discordConnection);
        return "project/settings";
    }
}

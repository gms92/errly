package io.errly.backend.controllers;

import io.errly.backend.application.usecase.project.CreateProjectUseCase;
import io.errly.backend.application.usecase.project.DeleteProjectUseCase;
import io.errly.backend.application.usecase.project.ListUserProjectsUseCase;
import io.errly.backend.application.usecase.discord.GetDiscordConnectionSummaryUseCase;
import io.errly.backend.application.usecase.slack.GetSlackWorkspaceSummaryUseCase;
import io.errly.backend.application.usecase.telegram.GetTelegramConnectionSummaryUseCase;
import io.errly.backend.domain.Plan;
import io.errly.backend.domain.PlanLimits;
import io.errly.backend.domain.Subscription;
import io.errly.backend.domain.User;
import io.errly.backend.domain.port.SubscriptionRepositoryPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;

@Controller
@RequestMapping("/projects")
public class ProjectController {
    private static final String ERRLY_GROUP_ID = "io.github.gms92";
    private static final String ERRLY_VERSION = "0.1.1";
    private static final String ERRLY_SPRING_BOOT2_ARTIFACT = "errly-spring-boot2";
    private static final String ERRLY_SPRING_BOOT3_ARTIFACT = "errly-spring-boot3";
    private static final String ERRLY_CORE_ARTIFACT = "errly-core";
    private static final String ERRLY_SPRING_BOOT2_COORDINATE = "'" + ERRLY_GROUP_ID + ":" + ERRLY_SPRING_BOOT2_ARTIFACT + ":" + ERRLY_VERSION + "'";
    private static final String ERRLY_SPRING_BOOT3_COORDINATE = "'" + ERRLY_GROUP_ID + ":" + ERRLY_SPRING_BOOT3_ARTIFACT + ":" + ERRLY_VERSION + "'";
    private static final String ERRLY_CORE_COORDINATE = "'" + ERRLY_GROUP_ID + ":" + ERRLY_CORE_ARTIFACT + ":" + ERRLY_VERSION + "'";
    private static final String ERRLY_SPRING_BOOT2_GRADLE = "implementation '" + ERRLY_GROUP_ID + ":" + ERRLY_SPRING_BOOT2_ARTIFACT + ":" + ERRLY_VERSION + "'";
    private static final String ERRLY_SPRING_BOOT3_GRADLE = "implementation '" + ERRLY_GROUP_ID + ":" + ERRLY_SPRING_BOOT3_ARTIFACT + ":" + ERRLY_VERSION + "'";
    private static final String ERRLY_CORE_GRADLE = "implementation '" + ERRLY_GROUP_ID + ":" + ERRLY_CORE_ARTIFACT + ":" + ERRLY_VERSION + "'";

    private final CreateProjectUseCase createProjectUseCase;
    private final ListUserProjectsUseCase listProjectsUseCase;
    private final DeleteProjectUseCase deleteProjectUseCase;
    private final UserRepositoryPort userRepo;
    private final SubscriptionRepositoryPort subscriptionRepo;
    private final GetSlackWorkspaceSummaryUseCase getSlackWorkspaceSummaryUseCase;
    private final GetDiscordConnectionSummaryUseCase getDiscordConnectionSummaryUseCase;
    private final GetTelegramConnectionSummaryUseCase getTelegramConnectionSummaryUseCase;
    private final String appBaseUrl;

    public ProjectController(CreateProjectUseCase createProjectUseCase,
                             ListUserProjectsUseCase listProjectsUseCase,
                             DeleteProjectUseCase deleteProjectUseCase,
                             UserRepositoryPort userRepo,
                             SubscriptionRepositoryPort subscriptionRepo,
                             GetSlackWorkspaceSummaryUseCase getSlackWorkspaceSummaryUseCase,
                             GetDiscordConnectionSummaryUseCase getDiscordConnectionSummaryUseCase,
                             GetTelegramConnectionSummaryUseCase getTelegramConnectionSummaryUseCase,
                             @Value("${app.base-url}") String appBaseUrl) {
        this.createProjectUseCase = createProjectUseCase;
        this.listProjectsUseCase = listProjectsUseCase;
        this.deleteProjectUseCase = deleteProjectUseCase;
        this.userRepo = userRepo;
        this.subscriptionRepo = subscriptionRepo;
        this.getSlackWorkspaceSummaryUseCase = getSlackWorkspaceSummaryUseCase;
        this.getDiscordConnectionSummaryUseCase = getDiscordConnectionSummaryUseCase;
        this.getTelegramConnectionSummaryUseCase = getTelegramConnectionSummaryUseCase;
        this.appBaseUrl = appBaseUrl;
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
        model.addAttribute("errlyGroupId", ERRLY_GROUP_ID);
        model.addAttribute("errlyVersion", ERRLY_VERSION);
        model.addAttribute("errlyErrorEndpoint", buildErrorEndpoint());
        model.addAttribute("errlySpringBoot2Artifact", ERRLY_SPRING_BOOT2_ARTIFACT);
        model.addAttribute("errlySpringBoot3Artifact", ERRLY_SPRING_BOOT3_ARTIFACT);
        model.addAttribute("errlyCoreArtifact", ERRLY_CORE_ARTIFACT);
        model.addAttribute("errlySpringBoot2Coordinate", ERRLY_SPRING_BOOT2_COORDINATE);
        model.addAttribute("errlySpringBoot3Coordinate", ERRLY_SPRING_BOOT3_COORDINATE);
        model.addAttribute("errlyCoreCoordinate", ERRLY_CORE_COORDINATE);
        model.addAttribute("errlySpringBoot2Gradle", ERRLY_SPRING_BOOT2_GRADLE);
        model.addAttribute("errlySpringBoot3Gradle", ERRLY_SPRING_BOOT3_GRADLE);
        model.addAttribute("errlyCoreGradle", ERRLY_CORE_GRADLE);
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
        GetTelegramConnectionSummaryUseCase.Output telegramConnection = getTelegramConnectionSummaryUseCase.execute(
                new GetTelegramConnectionSummaryUseCase.Input(principal.getName())
        );
        model.addAttribute("project", project);
        model.addAttribute("plan", plan);
        model.addAttribute("subscription", subscription);
        model.addAttribute("emailAlertLimit", PlanLimits.emailAlertLimitPerPeriodForPlan(plan));
        model.addAttribute("slackWorkspace", slackWorkspace);
        model.addAttribute("discordConnection", discordConnection);
        model.addAttribute("telegramConnection", telegramConnection);
        return "project/settings";
    }

    private String buildErrorEndpoint() {
        return appBaseUrl.replaceAll("/+$", "") + "/errors";
    }
}

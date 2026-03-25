package io.errly.backend.web;

import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.Plan;
import io.errly.backend.domain.Project;
import io.errly.backend.domain.Subscription;
import io.errly.backend.repository.ErrorDocumentRepository;
import io.errly.backend.repository.SubscriptionRepository;
import io.errly.backend.repository.UserRepository;
import io.errly.backend.service.PlanLimits;
import io.errly.backend.service.ProjectService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Controller
public class DashboardController {

    private final ProjectService projectService;
    private final ErrorDocumentRepository errorRepo;
    private final UserRepository userRepo;
    private final SubscriptionRepository subscriptionRepo;

    public DashboardController(ProjectService projectService, ErrorDocumentRepository errorRepo, UserRepository userRepo, SubscriptionRepository subscriptionRepo) {
        this.projectService = projectService;
        this.errorRepo = errorRepo;
        this.userRepo = userRepo;
        this.subscriptionRepo = subscriptionRepo;
    }

    @GetMapping("/dashboard")
    public String dashboard(@AuthenticationPrincipal UserDetails userDetails, Model model,
                            @RequestParam(required = false) String projectId) {
        String userId = userRepo.findByEmail(userDetails.getUsername())
            .orElseThrow().getId();

        Subscription subscription = subscriptionRepo.findByUserId(userId).orElse(null);
        if (subscription != null) {
            long planLimit = PlanLimits.forPlan(subscription.getPlan());
            int usagePercent = subscription.getPlan() == Plan.BUSINESS
                ? 0
                : (int) Math.min(100L, (subscription.getErrorCountCurrentPeriod() * 100L) / planLimit);
            model.addAttribute("subscription", subscription);
            model.addAttribute("usagePercent", usagePercent);
            model.addAttribute("planLimit", planLimit);
        }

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
    public String errorDetail(@PathVariable String id, Model model) {
        errorRepo.findById(id).ifPresent(error -> model.addAttribute("error", error));
        return "error-detail";
    }
}

package io.errly.backend.controllers;

import io.errly.backend.application.usecase.dashboard.GetDashboardUseCase;
import io.errly.backend.application.usecase.dashboard.GetErrorDetailUseCase;
import io.errly.backend.application.usecase.dashboard.GetTrackedMethodDetailUseCase;
import io.errly.backend.application.usecase.errorrule.IgnoreErrorUseCase;
import io.errly.backend.application.usecase.metrics.GetMetricsUseCase;
import io.errly.backend.application.usecase.errorrule.ReopenIgnoredErrorUseCase;
import io.errly.backend.application.usecase.errorrule.ResolveErrorUseCase;
import io.errly.backend.domain.ErrorAnalysisCategories;
import io.errly.backend.domain.Plan;
import io.errly.backend.domain.Subscription;
import io.errly.backend.domain.port.SubscriptionRepositoryPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.lang.reflect.Method;
import java.security.Principal;

@Controller
public class DashboardController {

    private final GetDashboardUseCase getDashboardUseCase;
    private final GetMetricsUseCase getMetricsUseCase;
    private final GetErrorDetailUseCase getErrorDetailUseCase;
    private final GetTrackedMethodDetailUseCase getTrackedMethodDetailUseCase;
    private final UserRepositoryPort userRepo;
    private final SubscriptionRepositoryPort subscriptionRepo;
    private final IgnoreErrorUseCase ignoreErrorUseCase;
    private final ReopenIgnoredErrorUseCase reopenIgnoredErrorUseCase;
    private final ResolveErrorUseCase resolveErrorUseCase;

    public DashboardController(GetDashboardUseCase getDashboardUseCase,
                               GetMetricsUseCase getMetricsUseCase,
                               GetErrorDetailUseCase getErrorDetailUseCase,
                               GetTrackedMethodDetailUseCase getTrackedMethodDetailUseCase,
                               UserRepositoryPort userRepo,
                               SubscriptionRepositoryPort subscriptionRepo,
                               IgnoreErrorUseCase ignoreErrorUseCase,
                               ReopenIgnoredErrorUseCase reopenIgnoredErrorUseCase,
                               ResolveErrorUseCase resolveErrorUseCase) {
        this.getDashboardUseCase = getDashboardUseCase;
        this.getMetricsUseCase = getMetricsUseCase;
        this.getErrorDetailUseCase = getErrorDetailUseCase;
        this.getTrackedMethodDetailUseCase = getTrackedMethodDetailUseCase;
        this.userRepo = userRepo;
        this.subscriptionRepo = subscriptionRepo;
        this.ignoreErrorUseCase = ignoreErrorUseCase;
        this.reopenIgnoredErrorUseCase = reopenIgnoredErrorUseCase;
        this.resolveErrorUseCase = resolveErrorUseCase;
    }

    @GetMapping("/dashboard")
    public String dashboard(Principal principal, Model model,
                            @RequestParam(required = false) String projectId) {
        var output = getDashboardUseCase.execute(new GetDashboardUseCase.Input(principal.getName(), projectId));
        model.addAttribute("subscription", output.subscription());
        model.addAttribute("usagePercent", output.usagePercent());
        model.addAttribute("planLimit", output.planLimit());
        model.addAttribute("projects", output.projects());
        model.addAttribute("currentErrors", output.currentErrors());
        model.addAttribute("ignoredErrors", output.ignoredErrors());
        model.addAttribute("resolvedErrors", output.resolvedErrors());
        model.addAttribute("trackedMethods", output.trackedMethods());
        model.addAttribute("selectedProjectId", output.selectedProjectId());
        return "dashboard";
    }

    @GetMapping("/metrics")
    public String metrics(Principal principal, Model model,
                          @RequestParam(required = false, defaultValue = "all") String projectId) {
        var output = getMetricsUseCase.execute(new GetMetricsUseCase.Input(principal.getName(), projectId));
        model.addAttribute("metrics", output);
        model.addAttribute("projects", output.projects());
        model.addAttribute("selectedProjectId", output.selectedProjectId());
        model.addAttribute("allProjectsEnabled", output.allProjectsEnabled());
        model.addAttribute("categoryFilterEnabled", output.categoryFilterEnabled());
        return "metrics";
    }

    @GetMapping("/errors/{id}")
    public String errorDetail(@PathVariable String id,
                              Principal principal,
                              Model model) {
        String userId = userRepo.findByEmail(principal.getName()).orElseThrow().getId();
        Subscription subscription = subscriptionRepo.findByUserId(userId).orElse(null);
        Plan plan = subscription != null ? subscription.getPlan() : Plan.FREE;
        var output = getErrorDetailUseCase.execute(new GetErrorDetailUseCase.Input(id, userId));
        if (output.error() == null) return "redirect:/dashboard";
        model.addAttribute("error", output.error());
        addAnalysisAttributes(model, output.error(), plan);
        return "error-detail";
    }

    @GetMapping("/tracked-methods/{id}")
    public String trackedMethodDetail(@PathVariable String id,
                                      Principal principal,
                                      Model model) {
        String userId = userRepo.findByEmail(principal.getName()).orElseThrow().getId();
        var output = getTrackedMethodDetailUseCase.execute(new GetTrackedMethodDetailUseCase.Input(id, userId));
        if (output.trackedMethod() == null) return "redirect:/dashboard";
        model.addAttribute("trackedMethod", output.trackedMethod());
        return "tracked-method-detail";
    }

    @PostMapping("/errors/{id}/ignore")
    public String ignoreError(@PathVariable String id,
                              Principal principal) {
        String userId = userRepo.findByEmail(principal.getName()).orElseThrow().getId();
        ignoreErrorUseCase.execute(new IgnoreErrorUseCase.Input(id, userId));
        return "redirect:/dashboard";
    }

    @PostMapping("/errors/{id}/resolve")
    public String resolveError(@PathVariable String id,
                               Principal principal) {
        String userId = userRepo.findByEmail(principal.getName()).orElseThrow().getId();
        resolveErrorUseCase.execute(new ResolveErrorUseCase.Input(id, userId));
        return "redirect:/dashboard";
    }

    @PostMapping("/errors/{id}/reopen")
    public String reopenIgnoredError(@PathVariable String id,
                                     Principal principal) {
        String userId = userRepo.findByEmail(principal.getName()).orElseThrow().getId();
        reopenIgnoredErrorUseCase.execute(new ReopenIgnoredErrorUseCase.Input(id, userId));
        return "redirect:/dashboard";
    }

    private void addAnalysisAttributes(Model model, Object error, Plan plan) {
        String analysisStatus = stringProperty(error, "analysisStatus");
        String category = stringProperty(error, "analysisCategory");
        String explanation = stringProperty(error, "analysisExplanation");
        String investigationPrompt = stringProperty(error, "analysisInvestigationPrompt");
        String clientInputLikelyCause = stringProperty(error, "clientInputLikelyCause");
        String clientInputNextCheck = stringProperty(error, "clientInputNextCheck");
        String legacyAnalysis = stringProperty(error, "analysis");

        boolean clientInputCategory = ErrorAnalysisCategories.CLIENT_INPUT_ERROR.equals(category);
        boolean clientInputGuidanceAvailable = clientInputCategory
                && (hasText(clientInputLikelyCause) || hasText(clientInputNextCheck));
        boolean analysisLocked = plan == null || plan == Plan.FREE;
        boolean structuredAvailable = !analysisLocked && hasStructuredAnalysis(
                analysisStatus,
                explanation,
                clientInputCategory ? null : investigationPrompt,
                clientInputGuidanceAvailable
        );
        boolean legacyAvailable = !analysisLocked && !structuredAvailable && hasText(legacyAnalysis);

        model.addAttribute("analysisStructured", structuredAvailable);
        model.addAttribute("analysisLegacy", legacyAvailable);
        model.addAttribute("analysisUnavailable", !structuredAvailable && !legacyAvailable);
        model.addAttribute("analysisLocked", analysisLocked);
        model.addAttribute("analysisCategory", category);
        model.addAttribute("analysisExplanation", explanation);
        model.addAttribute("analysisInvestigationPrompt", clientInputCategory ? null : investigationPrompt);
        model.addAttribute("analysisClientInputCategory", clientInputCategory);
        model.addAttribute("analysisClientInputLikelyCause", clientInputLikelyCause);
        model.addAttribute("analysisClientInputNextCheck", clientInputNextCheck);
        model.addAttribute("analysisClientInputGuidanceAvailable", clientInputGuidanceAvailable);
        model.addAttribute("analysisLegacyText", legacyAnalysis);
    }

    private boolean hasStructuredAnalysis(String analysisStatus,
                                          String explanation,
                                          String investigationPrompt,
                                          boolean clientInputGuidanceAvailable) {
        if ("FAILED".equals(analysisStatus) || "SKIPPED".equals(analysisStatus)) {
            return false;
        }
        return hasText(explanation) || hasText(investigationPrompt) || clientInputGuidanceAvailable;
    }

    private String stringProperty(Object target, String propertyName) {
        Object value = propertyValue(target, propertyName);
        return value != null ? value.toString() : null;
    }
    private Object propertyValue(Object target, String propertyName) {
        if (target == null) return null;
        String suffix = Character.toUpperCase(propertyName.charAt(0)) + propertyName.substring(1);
        try {
            Method getter = target.getClass().getMethod("get" + suffix);
            return getter.invoke(target);
        } catch (ReflectiveOperationException ignored) {
            try {
                Method getter = target.getClass().getMethod("is" + suffix);
                return getter.invoke(target);
            } catch (ReflectiveOperationException ignoredToo) {
                return null;
            }
        }
    }
    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}

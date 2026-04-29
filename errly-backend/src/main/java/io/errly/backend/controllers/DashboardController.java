package io.errly.backend.controllers;

import io.errly.backend.application.usecase.dashboard.GetDashboardUseCase;
import io.errly.backend.application.usecase.dashboard.GetErrorDetailUseCase;
import io.errly.backend.application.usecase.dashboard.GetTrackedMethodDetailUseCase;
import io.errly.backend.application.usecase.errorrule.IgnoreErrorUseCase;
import io.errly.backend.application.usecase.errorrule.ResolveErrorUseCase;
import io.errly.backend.domain.port.UserRepositoryPort;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.lang.reflect.Method;
import java.security.Principal;
import java.util.Collection;

@Controller
public class DashboardController {

    private final GetDashboardUseCase getDashboardUseCase;
    private final GetErrorDetailUseCase getErrorDetailUseCase;
    private final GetTrackedMethodDetailUseCase getTrackedMethodDetailUseCase;
    private final UserRepositoryPort userRepo;
    private final IgnoreErrorUseCase ignoreErrorUseCase;
    private final ResolveErrorUseCase resolveErrorUseCase;

    public DashboardController(GetDashboardUseCase getDashboardUseCase,
                               GetErrorDetailUseCase getErrorDetailUseCase,
                               GetTrackedMethodDetailUseCase getTrackedMethodDetailUseCase,
                               UserRepositoryPort userRepo,
                               IgnoreErrorUseCase ignoreErrorUseCase,
                               ResolveErrorUseCase resolveErrorUseCase) {
        this.getDashboardUseCase = getDashboardUseCase;
        this.getErrorDetailUseCase = getErrorDetailUseCase;
        this.getTrackedMethodDetailUseCase = getTrackedMethodDetailUseCase;
        this.userRepo = userRepo;
        this.ignoreErrorUseCase = ignoreErrorUseCase;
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
        model.addAttribute("errors", output.errors());
        model.addAttribute("trackedMethods", output.trackedMethods());
        model.addAttribute("selectedProjectId", output.selectedProjectId());
        return "dashboard";
    }

    @GetMapping("/errors/{id}")
    public String errorDetail(@PathVariable String id,
                              Principal principal,
                              Model model) {
        String userId = userRepo.findByEmail(principal.getName()).orElseThrow().getId();
        var output = getErrorDetailUseCase.execute(new GetErrorDetailUseCase.Input(id, userId));
        if (output.error() == null) return "redirect:/dashboard";
        model.addAttribute("error", output.error());
        addAnalysisAttributes(model, output.error());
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

    private void addAnalysisAttributes(Model model, Object error) {
        String analysisStatus = stringProperty(error, "analysisStatus");
        String summary = stringProperty(error, "analysisSummary");
        String probableRootCause = stringProperty(error, "analysisProbableRootCause");
        Collection<?> alternativeHypotheses = collectionProperty(error, "analysisAlternativeHypotheses");
        Collection<?> observedEvidence = collectionProperty(error, "analysisObservedEvidence");
        Collection<?> validationSteps = collectionProperty(error, "analysisValidationSteps");
        Collection<?> suggestedFix = collectionProperty(error, "analysisSuggestedFix");
        String confidence = stringProperty(error, "analysisConfidence");
        String legacyAnalysis = stringProperty(error, "analysis");

        boolean structuredAvailable = hasStructuredAnalysis(analysisStatus, summary, probableRootCause,
                alternativeHypotheses, observedEvidence, validationSteps, suggestedFix, confidence);
        boolean legacyAvailable = !structuredAvailable && hasText(legacyAnalysis);

        model.addAttribute("analysisStructured", structuredAvailable);
        model.addAttribute("analysisLegacy", legacyAvailable);
        model.addAttribute("analysisUnavailable", !structuredAvailable && !legacyAvailable);
        model.addAttribute("analysisSummary", summary);
        model.addAttribute("analysisProbableRootCause", probableRootCause);
        model.addAttribute("analysisAlternativeHypotheses", alternativeHypotheses);
        model.addAttribute("analysisObservedEvidence", observedEvidence);
        model.addAttribute("analysisValidationSteps", validationSteps);
        model.addAttribute("analysisSuggestedFix", suggestedFix);
        model.addAttribute("analysisConfidence", confidence);
        model.addAttribute("analysisLegacyText", legacyAnalysis);
    }

    private boolean hasStructuredAnalysis(String analysisStatus,
                                          String summary,
                                          String probableRootCause,
                                          Collection<?> alternativeHypotheses,
                                          Collection<?> observedEvidence,
                                          Collection<?> validationSteps,
                                          Collection<?> suggestedFix,
                                          String confidence) {
        if ("FAILED".equals(analysisStatus) || "SKIPPED".equals(analysisStatus)) {
            return false;
        }
        return hasText(summary)
                || hasText(probableRootCause)
                || hasText(confidence)
                || hasItems(alternativeHypotheses)
                || hasItems(observedEvidence)
                || hasItems(validationSteps)
                || hasItems(suggestedFix);
    }

    private String stringProperty(Object target, String propertyName) {
        Object value = propertyValue(target, propertyName);
        return value != null ? value.toString() : null;
    }

    private Collection<?> collectionProperty(Object target, String propertyName) {
        Object value = propertyValue(target, propertyName);
        return value instanceof Collection<?> collection ? collection : null;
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

    private boolean hasItems(Collection<?> values) {
        return values != null && !values.isEmpty();
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}

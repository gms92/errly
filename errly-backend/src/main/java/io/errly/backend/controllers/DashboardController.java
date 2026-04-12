package io.errly.backend.controllers;

import io.errly.backend.application.usecase.dashboard.GetDashboardUseCase;
import io.errly.backend.application.usecase.dashboard.GetErrorDetailUseCase;
import io.errly.backend.application.usecase.dashboard.GetTrackedMethodDetailUseCase;
import io.errly.backend.application.usecase.errorrule.IgnoreErrorUseCase;
import io.errly.backend.application.usecase.errorrule.ResolveErrorUseCase;
import io.errly.backend.domain.port.UserRepositoryPort;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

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
    public String dashboard(@AuthenticationPrincipal UserDetails userDetails, Model model,
                            @RequestParam(required = false) String projectId) {
        var output = getDashboardUseCase.execute(new GetDashboardUseCase.Input(userDetails.getUsername(), projectId));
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
                              @AuthenticationPrincipal UserDetails userDetails,
                              Model model) {
        String userId = userRepo.findByEmail(userDetails.getUsername()).orElseThrow().getId();
        var output = getErrorDetailUseCase.execute(new GetErrorDetailUseCase.Input(id, userId));
        if (output.error() == null) return "redirect:/dashboard";
        model.addAttribute("error", output.error());
        return "error-detail";
    }

    @GetMapping("/tracked-methods/{id}")
    public String trackedMethodDetail(@PathVariable String id,
                                      @AuthenticationPrincipal UserDetails userDetails,
                                      Model model) {
        String userId = userRepo.findByEmail(userDetails.getUsername()).orElseThrow().getId();
        var output = getTrackedMethodDetailUseCase.execute(new GetTrackedMethodDetailUseCase.Input(id, userId));
        if (output.trackedMethod() == null) return "redirect:/dashboard";
        model.addAttribute("trackedMethod", output.trackedMethod());
        return "tracked-method-detail";
    }

    @PostMapping("/errors/{id}/ignore")
    public String ignoreError(@PathVariable String id,
                              @AuthenticationPrincipal UserDetails userDetails) {
        String userId = userRepo.findByEmail(userDetails.getUsername()).orElseThrow().getId();
        ignoreErrorUseCase.execute(new IgnoreErrorUseCase.Input(id, userId));
        return "redirect:/dashboard";
    }

    @PostMapping("/errors/{id}/resolve")
    public String resolveError(@PathVariable String id,
                               @AuthenticationPrincipal UserDetails userDetails) {
        String userId = userRepo.findByEmail(userDetails.getUsername()).orElseThrow().getId();
        resolveErrorUseCase.execute(new ResolveErrorUseCase.Input(id, userId));
        return "redirect:/dashboard";
    }
}

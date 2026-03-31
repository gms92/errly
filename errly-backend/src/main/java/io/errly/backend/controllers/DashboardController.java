package io.errly.backend.controllers;

import io.errly.backend.application.usecase.dashboard.GetDashboardUseCase;
import io.errly.backend.application.usecase.dashboard.GetErrorDetailUseCase;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
public class DashboardController {

    private final GetDashboardUseCase getDashboardUseCase;
    private final GetErrorDetailUseCase getErrorDetailUseCase;

    public DashboardController(GetDashboardUseCase getDashboardUseCase, GetErrorDetailUseCase getErrorDetailUseCase) {
        this.getDashboardUseCase = getDashboardUseCase;
        this.getErrorDetailUseCase = getErrorDetailUseCase;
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
        model.addAttribute("selectedProjectId", output.selectedProjectId());
        return "dashboard";
    }

    @GetMapping("/errors/{id}")
    public String errorDetail(@PathVariable String id, Model model) {
        var output = getErrorDetailUseCase.execute(new GetErrorDetailUseCase.Input(id));
        if (output.error() != null) model.addAttribute("error", output.error());
        return "error-detail";
    }
}

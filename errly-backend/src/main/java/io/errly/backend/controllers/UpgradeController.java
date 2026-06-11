package io.errly.backend.controllers;

import io.errly.backend.application.usecase.billing.GetProBetaStatusUseCase;
import io.errly.backend.domain.Plan;
import io.errly.backend.domain.PlanLimits;
import io.errly.backend.domain.Subscription;
import io.errly.backend.domain.port.ProWaitlistRepositoryPort;
import io.errly.backend.domain.port.SubscriptionRepositoryPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import java.security.Principal;

@Controller
public class UpgradeController {

    private final UserRepositoryPort userRepo;
    private final SubscriptionRepositoryPort subscriptionRepo;
    private final GetProBetaStatusUseCase getProBetaStatusUseCase;
    private final ProWaitlistRepositoryPort proWaitlistRepository;

    public UpgradeController(UserRepositoryPort userRepo,
                             SubscriptionRepositoryPort subscriptionRepo,
                             GetProBetaStatusUseCase getProBetaStatusUseCase,
                             ProWaitlistRepositoryPort proWaitlistRepository) {
        this.userRepo = userRepo;
        this.subscriptionRepo = subscriptionRepo;
        this.getProBetaStatusUseCase = getProBetaStatusUseCase;
        this.proWaitlistRepository = proWaitlistRepository;
    }

    @GetMapping("/upgrade")
    public String upgradePage(Principal principal, Model model) {
        String userId = userRepo.findByEmail(principal.getName()).orElseThrow().getId();
        Subscription subscription = subscriptionRepo.findByUserId(userId).orElse(null);
        Plan currentPlan = subscription != null ? subscription.getPlan() : Plan.FREE;
        var betaStatus = getProBetaStatusUseCase.execute();
        boolean waitlistJoined = proWaitlistRepository.findByUserId(userId).isPresent();

        model.addAttribute("currentPlan", currentPlan);
        model.addAttribute("canManageBilling", isStripeManaged(subscription));
        model.addAttribute("proBetaFull", betaStatus.full());
        model.addAttribute("proBetaRemainingSlots", betaStatus.remainingSlots());
        model.addAttribute("waitlistJoined", waitlistJoined);
        model.addAttribute("freeProjectLimit", PlanLimits.FREE_PROJECT_LIMIT);
        model.addAttribute("proProjectLimit", PlanLimits.PRO_PROJECT_LIMIT);
        model.addAttribute("freeRetentionDays", PlanLimits.FREE_RETENTION_DAYS);
        model.addAttribute("proRetentionDays", PlanLimits.PRO_RETENTION_DAYS);
        model.addAttribute("freeAiAnalysisLimit", PlanLimits.FREE_AI_ANALYSIS_LIMIT_PER_PERIOD);
        model.addAttribute("proAiAnalysisLimit", PlanLimits.PRO_AI_ANALYSIS_LIMIT_PER_PERIOD);
        return "upgrade";
    }

    private boolean isStripeManaged(Subscription subscription) {
        return subscription != null
                && "stripe".equalsIgnoreCase(subscription.getPaymentProvider())
                && subscription.getExternalSubscriptionId() != null
                && !subscription.getExternalSubscriptionId().isBlank();
    }
}

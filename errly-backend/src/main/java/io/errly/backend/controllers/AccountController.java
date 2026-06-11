package io.errly.backend.controllers;

import io.errly.backend.application.usecase.account.DeleteAccountUseCase;
import io.errly.backend.domain.Plan;
import io.errly.backend.domain.Subscription;
import io.errly.backend.domain.port.SubscriptionRepositoryPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;

@Controller
@RequestMapping("/account")
public class AccountController {

    private final DeleteAccountUseCase deleteAccountUseCase;
    private final UserRepositoryPort userRepo;
    private final SubscriptionRepositoryPort subscriptionRepo;

    public AccountController(DeleteAccountUseCase deleteAccountUseCase,
                             UserRepositoryPort userRepo,
                             SubscriptionRepositoryPort subscriptionRepo) {
        this.deleteAccountUseCase = deleteAccountUseCase;
        this.userRepo = userRepo;
        this.subscriptionRepo = subscriptionRepo;
    }

    @GetMapping("/settings")
    public String settingsPage(Principal principal, Model model) {
        model.addAttribute("email", principal.getName());
        String userId = userRepo.findByEmail(principal.getName()).orElseThrow().getId();
        Subscription subscription = subscriptionRepo.findByUserId(userId).orElse(null);
        Plan plan = subscription != null ? subscription.getPlan() : Plan.FREE;
        model.addAttribute("plan", plan);
        model.addAttribute("subscription", subscription);
        model.addAttribute("canManageBilling", isStripeManaged(subscription));
        model.addAttribute("scheduledCancellation", subscription != null && subscription.isCancelAtPeriodEnd());
        model.addAttribute("scheduledCancellationDate", subscription != null ? subscription.getScheduledCancelAt() : null);
        return "account/settings";
    }

    @PostMapping("/delete")
    public String deleteAccount(@RequestParam String confirmEmail,
                                Principal principal,
                                HttpServletRequest request) {
        if (!confirmEmail.equalsIgnoreCase(principal.getName())) {
            return "redirect:/account/settings?error=email";
        }
        String userId = userRepo.findByEmail(principal.getName()).orElseThrow().getId();
        deleteAccountUseCase.execute(new DeleteAccountUseCase.Input(userId));
        request.getSession().invalidate();
        return "redirect:/dashboard";
    }

    private boolean isStripeManaged(Subscription subscription) {
        return subscription != null
                && "stripe".equalsIgnoreCase(subscription.getPaymentProvider())
                && subscription.getExternalSubscriptionId() != null
                && !subscription.getExternalSubscriptionId().isBlank();
    }
}

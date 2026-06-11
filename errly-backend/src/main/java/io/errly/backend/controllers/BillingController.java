package io.errly.backend.controllers;

import io.errly.backend.application.usecase.billing.CreateStripeCheckoutSessionUseCase;
import io.errly.backend.application.usecase.billing.CreateStripeCustomerPortalSessionUseCase;
import io.errly.backend.application.usecase.billing.HandleStripeWebhookUseCase;
import io.errly.backend.application.usecase.billing.JoinProWaitlistUseCase;
import io.errly.backend.application.usecase.billing.ProBetaFullException;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;

import java.security.Principal;

@Controller
public class BillingController {

    private final CreateStripeCheckoutSessionUseCase createStripeCheckoutSessionUseCase;
    private final CreateStripeCustomerPortalSessionUseCase createStripeCustomerPortalSessionUseCase;
    private final HandleStripeWebhookUseCase handleStripeWebhookUseCase;
    private final JoinProWaitlistUseCase joinProWaitlistUseCase;

    public BillingController(CreateStripeCheckoutSessionUseCase createStripeCheckoutSessionUseCase,
                             CreateStripeCustomerPortalSessionUseCase createStripeCustomerPortalSessionUseCase,
                             HandleStripeWebhookUseCase handleStripeWebhookUseCase,
                             JoinProWaitlistUseCase joinProWaitlistUseCase) {
        this.createStripeCheckoutSessionUseCase = createStripeCheckoutSessionUseCase;
        this.createStripeCustomerPortalSessionUseCase = createStripeCustomerPortalSessionUseCase;
        this.handleStripeWebhookUseCase = handleStripeWebhookUseCase;
        this.joinProWaitlistUseCase = joinProWaitlistUseCase;
    }

    @GetMapping("/upgrade/checkout")
    public String checkout(Principal principal) {
        try {
            var output = createStripeCheckoutSessionUseCase.execute(
                    new CreateStripeCheckoutSessionUseCase.Input(principal.getName())
            );
            return "redirect:" + output.url();
        } catch (ProBetaFullException e) {
            return "redirect:/upgrade?billing=beta-full";
        } catch (IllegalStateException e) {
            if (e.getMessage() != null && e.getMessage().contains("active Stripe subscription")) {
                return "redirect:/upgrade?billing=already-active";
            }
            return "redirect:/upgrade?billing=unavailable";
        }
    }

    @GetMapping("/account/billing")
    public String billingPortal(Principal principal) {
        try {
            var output = createStripeCustomerPortalSessionUseCase.execute(
                    new CreateStripeCustomerPortalSessionUseCase.Input(principal.getName())
            );
            return "redirect:" + output.url();
        } catch (IllegalStateException e) {
            return "redirect:/account/settings?billing=unavailable";
        }
    }

    @PostMapping("/upgrade/waitlist")
    public String joinWaitlist(Principal principal) {
        var output = joinProWaitlistUseCase.execute(new JoinProWaitlistUseCase.Input(principal.getName()));
        return output.alreadyJoined()
                ? "redirect:/upgrade?waitlist=already-joined"
                : "redirect:/upgrade?waitlist=joined";
    }

    @PostMapping("/billing/stripe/webhook")
    public ResponseEntity<Void> webhook(@RequestBody String payload,
                                        @RequestHeader("Stripe-Signature") String signatureHeader) {
        try {
            handleStripeWebhookUseCase.execute(new HandleStripeWebhookUseCase.Input(payload, signatureHeader));
            return ResponseEntity.ok().build();
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().build();
        } catch (IllegalStateException e) {
            return ResponseEntity.status(503).build();
        }
    }
}

package io.errly.backend.controllers;

import io.errly.backend.application.usecase.account.DeleteAccountUseCase;
import io.errly.backend.domain.port.UserRepositoryPort;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
@RequestMapping("/account")
public class AccountController {

    private final DeleteAccountUseCase deleteAccountUseCase;
    private final UserRepositoryPort userRepo;

    public AccountController(DeleteAccountUseCase deleteAccountUseCase, UserRepositoryPort userRepo) {
        this.deleteAccountUseCase = deleteAccountUseCase;
        this.userRepo = userRepo;
    }

    @GetMapping("/settings")
    public String settingsPage(@AuthenticationPrincipal UserDetails userDetails, Model model) {
        model.addAttribute("email", userDetails.getUsername());
        return "account/settings";
    }

    @PostMapping("/delete")
    public String deleteAccount(@RequestParam String confirmEmail,
                                @AuthenticationPrincipal UserDetails userDetails,
                                HttpServletRequest request) {
        if (!confirmEmail.equalsIgnoreCase(userDetails.getUsername())) {
            return "redirect:/account/settings?error=email";
        }
        String userId = userRepo.findByEmail(userDetails.getUsername()).orElseThrow().getId();
        deleteAccountUseCase.execute(new DeleteAccountUseCase.Input(userId));
        request.getSession().invalidate();
        return "redirect:/auth/login?deleted=true";
    }
}

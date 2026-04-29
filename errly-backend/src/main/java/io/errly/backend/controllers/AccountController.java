package io.errly.backend.controllers;

import io.errly.backend.application.usecase.account.DeleteAccountUseCase;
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

    public AccountController(DeleteAccountUseCase deleteAccountUseCase, UserRepositoryPort userRepo) {
        this.deleteAccountUseCase = deleteAccountUseCase;
        this.userRepo = userRepo;
    }

    @GetMapping("/settings")
    public String settingsPage(Principal principal, Model model) {
        model.addAttribute("email", principal.getName());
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
        return "redirect:/auth/login?deleted=true";
    }
}

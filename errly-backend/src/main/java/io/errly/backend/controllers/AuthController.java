package io.errly.backend.controllers;

import io.errly.backend.application.usecase.auth.RegisterUserUseCase;
import io.errly.backend.application.usecase.auth.RequestPasswordResetUseCase;
import io.errly.backend.application.usecase.auth.ResetPasswordUseCase;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.util.UriComponentsBuilder;

@Controller
@RequestMapping("/auth")
public class AuthController {

    private final RegisterUserUseCase registerUseCase;
    private final RequestPasswordResetUseCase requestPasswordResetUseCase;
    private final ResetPasswordUseCase resetPasswordUseCase;

    public AuthController(RegisterUserUseCase registerUseCase,
                          RequestPasswordResetUseCase requestPasswordResetUseCase,
                          ResetPasswordUseCase resetPasswordUseCase) {
        this.registerUseCase = registerUseCase;
        this.requestPasswordResetUseCase = requestPasswordResetUseCase;
        this.resetPasswordUseCase = resetPasswordUseCase;
    }

    @GetMapping("/login")
    public String loginAlias(@RequestParam(required = false) String error,
                             @RequestParam(required = false) String logout,
                             @RequestParam(required = false) String registered,
                             @RequestParam(required = false) String reset,
                             @RequestParam(required = false) String deleted) {
        UriComponentsBuilder redirect = UriComponentsBuilder.fromPath("/login");
        if (error != null) {
            redirect.queryParam("error", error);
        }
        if (logout != null) {
            redirect.queryParam("logout", logout);
        }
        if (registered != null) {
            redirect.queryParam("registered", registered);
        }
        if (reset != null) {
            redirect.queryParam("reset", reset);
        }
        if (deleted != null) {
            redirect.queryParam("deleted", deleted);
        }
        return "redirect:" + redirect.toUriString();
    }

    @GetMapping("/register")
    public String registerPage() {
        return "auth/register";
    }

    @GetMapping("/forgot-password")
    public String forgotPasswordPage() {
        return "auth/forgot-password";
    }

    @PostMapping("/forgot-password")
    public String forgotPassword(@RequestParam String email) {
        requestPasswordResetUseCase.execute(new RequestPasswordResetUseCase.Input(email));
        return "redirect:/auth/forgot-password?sent=true";
    }

    @GetMapping("/reset-password")
    public String resetPasswordPage(@RequestParam String token, Model model) {
        model.addAttribute("token", token);
        return "auth/reset-password";
    }

    @PostMapping("/reset-password")
    public String resetPassword(@RequestParam String token,
                                @RequestParam String password,
                                @RequestParam String confirmPassword,
                                Model model) {
        if (!password.equals(confirmPassword)) {
            model.addAttribute("error", "Passwords do not match");
            model.addAttribute("token", token);
            return "auth/reset-password";
        }

        try {
            resetPasswordUseCase.execute(new ResetPasswordUseCase.Input(token, password));
            return "redirect:/login?reset=success";
        } catch (IllegalArgumentException e) {
            model.addAttribute("error", e.getMessage());
            model.addAttribute("token", token);
            return "auth/reset-password";
        }
    }

    @PostMapping("/register")
    public String register(@RequestParam String email, @RequestParam String password, Model model) {
        try {
            registerUseCase.execute(new RegisterUserUseCase.Input(email, password));
            return "redirect:/login?registered=true";
        } catch (IllegalArgumentException e) {
            model.addAttribute("error", e.getMessage());
            return "auth/register";
        }
    }
}

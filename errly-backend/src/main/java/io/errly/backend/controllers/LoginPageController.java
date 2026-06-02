package io.errly.backend.controllers;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
public class LoginPageController {

    @GetMapping("/login")
    public String loginPage(@RequestParam(required = false) String error,
                            @RequestParam(required = false) String logout,
                            Model model) {
        if (logout != null) {
            model.addAttribute("message", "Signed out successfully.");
        }
        if ("email_not_found".equals(error)) {
            model.addAttribute("error", "Email does not exist");
        } else if (error != null) {
            model.addAttribute("error", "Invalid email or password");
        }
        return "auth/login";
    }
}

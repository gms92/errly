package io.errly.backend.controllers;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class LegalController {

    private final String privacyContactEmail;

    public LegalController(@Value("${app.privacy-contact-email:errly.alerts@gmail.com}") String privacyContactEmail) {
        this.privacyContactEmail = privacyContactEmail;
    }

    @GetMapping("/privacy")
    public String privacy(Model model) {
        model.addAttribute("privacyContactEmail", privacyContactEmail);
        return "legal/privacy";
    }

    @GetMapping("/cookies")
    public String cookies() {
        return "legal/cookies";
    }

    @GetMapping("/terms")
    public String terms() {
        return "legal/terms";
    }

    @GetMapping("/lgpd")
    public String lgpd(Model model) {
        model.addAttribute("privacyContactEmail", privacyContactEmail);
        return "legal/lgpd";
    }

    @GetMapping("/subprocessors")
    public String subprocessors() {
        return "legal/subprocessors";
    }

    @GetMapping("/docs")
    public String docs() {
        return "public/docs";
    }

    @GetMapping("/contact")
    public String contact(Model model) {
        model.addAttribute("privacyContactEmail", privacyContactEmail);
        return "public/contact";
    }
}

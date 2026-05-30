package io.errly.backend.controllers;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class LegalController {

    private final String privacyContactEmail;
    private final String appBaseUrl;

    public LegalController(@Value("${app.privacy-contact-email:errly.alerts@gmail.com}") String privacyContactEmail,
                           @Value("${app.base-url}") String appBaseUrl) {
        this.privacyContactEmail = privacyContactEmail;
        this.appBaseUrl = appBaseUrl;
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

    @GetMapping("/docs")
    public String docs(Model model) {
        model.addAttribute("errlyErrorEndpoint", buildErrorEndpoint());
        return "public/docs";
    }

    @GetMapping("/contact")
    public String contact(Model model) {
        model.addAttribute("privacyContactEmail", privacyContactEmail);
        return "public/contact";
    }

    private String buildErrorEndpoint() {
        return appBaseUrl.replaceAll("/+$", "") + "/errors";
    }
}

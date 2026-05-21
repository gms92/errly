package io.errly.backend.controllers;

import io.errly.backend.config.LocalDevAccount;
import io.errly.backend.config.LocalDevAccountCatalog;
import io.errly.backend.config.LocalDevAuthAutoLoginFilter;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.context.annotation.Profile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
@Profile("dev")
public class LocalDevAccountController {

    private final LocalDevAccountCatalog accountCatalog;

    public LocalDevAccountController(LocalDevAccountCatalog accountCatalog) {
        this.accountCatalog = accountCatalog;
    }

    @GetMapping("/dev/accounts")
    public String accounts(HttpServletRequest request, Model model) {
        String currentEmail = currentEmail(request);
        model.addAttribute("accounts", accountCatalog.accounts());
        model.addAttribute("currentEmail", currentEmail);
        return "dev/accounts";
    }

    @GetMapping("/dev/accounts/switch")
    public String switchAccount(@RequestParam String email,
                                @RequestParam(defaultValue = "/dashboard") String redirectTo,
                                HttpServletRequest request) {
        LocalDevAccount account = accountCatalog.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("Unknown local dev account"));
        request.getSession(true).setAttribute(LocalDevAuthAutoLoginFilter.SESSION_EMAIL_KEY, account.email());
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                account.email(),
                null,
                AuthorityUtils.createAuthorityList("ROLE_USER")
        ));
        return "redirect:" + redirectTo;
    }

    private String currentEmail(HttpServletRequest request) {
        Object email = request.getSession(true).getAttribute(LocalDevAuthAutoLoginFilter.SESSION_EMAIL_KEY);
        if (email instanceof String sessionEmail) {
            return accountCatalog.findByEmail(sessionEmail)
                    .map(LocalDevAccount::email)
                    .orElseGet(accountCatalog::defaultEmail);
        }
        return accountCatalog.defaultEmail();
    }
}

package io.errly.backend.config;

import io.errly.backend.domain.Plan;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

@Component
@Profile("dev")
public class LocalDevAccountCatalog {

    private final List<LocalDevAccount> accounts;

    public LocalDevAccountCatalog(LocalDevAuthProperties properties) {
        String primaryEmail = normalizeEmail(properties.email());
        String freeEmail = buildFreeEmail(primaryEmail);
        String password = properties.password();
        this.accounts = List.of(
                new LocalDevAccount("Local Dev PRO", primaryEmail, password, Plan.PRO),
                new LocalDevAccount("Local Dev FREE", freeEmail, password, Plan.FREE)
        );
    }

    public List<LocalDevAccount> accounts() {
        return accounts;
    }

    public Optional<LocalDevAccount> findByEmail(String email) {
        String normalized = normalizeEmail(email);
        return accounts.stream()
                .filter(account -> account.email().equals(normalized))
                .findFirst();
    }

    public String defaultEmail() {
        return accounts.get(0).email();
    }

    private static String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }

    private static String buildFreeEmail(String email) {
        int at = email.indexOf('@');
        if (at < 0) {
            return email + "-free";
        }
        return email.substring(0, at) + "-free" + email.substring(at);
    }
}

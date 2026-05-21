package io.errly.backend.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Profile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
@Profile("dev")
public class LocalDevAuthAutoLoginFilter extends OncePerRequestFilter {

    public static final String SESSION_EMAIL_KEY = "ERRLY_LOCAL_DEV_EMAIL";

    private final LocalDevAuthProperties properties;
    private final LocalDevAccountCatalog accountCatalog;

    public LocalDevAuthAutoLoginFilter(LocalDevAuthProperties properties, LocalDevAccountCatalog accountCatalog) {
        this.properties = properties;
        this.accountCatalog = accountCatalog;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        if (properties.enabled()
                && isLoopbackRequest(request)
                && SecurityContextHolder.getContext().getAuthentication() == null) {
            String email = resolveSessionEmail(request);
            var authentication = new UsernamePasswordAuthenticationToken(
                    email,
                    null,
                    AuthorityUtils.createAuthorityList("ROLE_USER")
            );
            authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
            SecurityContextHolder.getContext().setAuthentication(authentication);
        }

        filterChain.doFilter(request, response);
    }

    private String resolveSessionEmail(HttpServletRequest request) {
        var session = request.getSession(true);
        Object email = session.getAttribute(SESSION_EMAIL_KEY);
        if (email instanceof String sessionEmail) {
            return accountCatalog.findByEmail(sessionEmail)
                    .map(LocalDevAccount::email)
                    .orElseGet(accountCatalog::defaultEmail);
        }
        String defaultEmail = accountCatalog.defaultEmail();
        session.setAttribute(SESSION_EMAIL_KEY, defaultEmail);
        return defaultEmail;
    }

    private boolean isLoopbackRequest(HttpServletRequest request) {
        String remoteAddr = request.getRemoteAddr();
        return remoteAddr == null
                || remoteAddr.isBlank()
                || "127.0.0.1".equals(remoteAddr)
                || "::1".equals(remoteAddr)
                || "0:0:0:0:0:0:0:1".equals(remoteAddr);
    }
}

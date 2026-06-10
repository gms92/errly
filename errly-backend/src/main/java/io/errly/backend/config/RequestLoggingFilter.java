package io.errly.backend.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class RequestLoggingFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(RequestLoggingFilter.class);
    private static final Pattern PROJECT_PATH_PATTERN = Pattern.compile("^/projects/([^/]+)(?:/.*)?$");

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        long startedAt = System.currentTimeMillis();
        String requestId = Optional.ofNullable(request.getHeader("X-Request-Id"))
                .filter(value -> !value.isBlank())
                .orElseGet(() -> UUID.randomUUID().toString());

        MDC.put("requestId", requestId);
        putIfPresent("projectId", resolveProjectId(request.getRequestURI()));

        try {
            putAuthenticatedPrincipal();
            log.info("event=request.started requestId={} method={} path={}",
                    requestId, request.getMethod(), request.getRequestURI());
            filterChain.doFilter(request, response);
        } finally {
            putAuthenticatedPrincipal();
            long durationMs = System.currentTimeMillis() - startedAt;
            log.info("event=request.completed requestId={} method={} path={} status={} durationMs={}",
                    requestId, request.getMethod(), request.getRequestURI(), response.getStatus(), durationMs);
            MDC.clear();
        }
    }

    private void putAuthenticatedPrincipal() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated() || authentication.getName() == null) {
            return;
        }
        putIfPresent("userId", authentication.getName());
    }

    private String resolveProjectId(String path) {
        Matcher matcher = PROJECT_PATH_PATTERN.matcher(path);
        if (!matcher.matches()) {
            return null;
        }
        return matcher.group(1);
    }

    private void putIfPresent(String key, String value) {
        if (value == null || value.isBlank()) {
            return;
        }
        MDC.put(key, value);
    }
}

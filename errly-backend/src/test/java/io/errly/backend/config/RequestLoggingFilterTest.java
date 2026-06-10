package io.errly.backend.config;

import jakarta.servlet.ServletException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.io.IOException;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class RequestLoggingFilterTest {

    private final RequestLoggingFilter filter = new RequestLoggingFilter();

    @AfterEach
    void tearDown() {
        MDC.clear();
        SecurityContextHolder.clearContext();
    }

    @Test
    void populatesMdcDuringRequestAndClearsItAfterCompletion() throws ServletException, IOException {
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated("user-1", "secret", java.util.List.of())
        );

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/projects/proj-1/settings");
        request.addHeader("X-Request-Id", "req-123");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<String> requestIdInsideChain = new AtomicReference<>();
        AtomicReference<String> userIdInsideChain = new AtomicReference<>();
        AtomicReference<String> projectIdInsideChain = new AtomicReference<>();

        filter.doFilter(request, response, (req, res) -> {
            requestIdInsideChain.set(MDC.get("requestId"));
            userIdInsideChain.set(MDC.get("userId"));
            projectIdInsideChain.set(MDC.get("projectId"));
            ((MockHttpServletResponse) res).setStatus(204);
        });

        assertThat(requestIdInsideChain.get()).isEqualTo("req-123");
        assertThat(userIdInsideChain.get()).isEqualTo("user-1");
        assertThat(projectIdInsideChain.get()).isEqualTo("proj-1");
        assertThat(MDC.getCopyOfContextMap()).isNull();
    }
}

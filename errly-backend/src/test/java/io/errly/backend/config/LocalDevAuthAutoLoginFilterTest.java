package io.errly.backend.config;

import jakarta.servlet.ServletException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;

class LocalDevAuthAutoLoginFilterTest {

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void authenticatesLoopbackRequestWhenEnabled() throws ServletException, IOException {
        LocalDevAuthAutoLoginFilter filter = new LocalDevAuthAutoLoginFilter(
                new LocalDevAuthProperties(true, "localdev@errly.local", "secret123"),
                new LocalDevAccountCatalog(new LocalDevAuthProperties(true, "localdev@errly.local", "secret123"))
        );
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/dashboard");
        request.setRemoteAddr("127.0.0.1");

        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNotNull();
        assertThat(SecurityContextHolder.getContext().getAuthentication().getName())
                .isEqualTo("localdev@errly.local");
    }

    @Test
    void createsSessionForLoopbackRequestWhenEnabled() throws ServletException, IOException {
        LocalDevAuthAutoLoginFilter filter = new LocalDevAuthAutoLoginFilter(
                new LocalDevAuthProperties(true, "localdev@errly.local", "secret123"),
                new LocalDevAccountCatalog(new LocalDevAuthProperties(true, "localdev@errly.local", "secret123"))
        );
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/dashboard");
        request.setRemoteAddr("127.0.0.1");

        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

        assertThat(request.getSession(false)).isNotNull();
    }

    @Test
    void doesNotAuthenticateNonLoopbackRequest() throws ServletException, IOException {
        LocalDevAuthAutoLoginFilter filter = new LocalDevAuthAutoLoginFilter(
                new LocalDevAuthProperties(true, "localdev@errly.local", "secret123"),
                new LocalDevAccountCatalog(new LocalDevAuthProperties(true, "localdev@errly.local", "secret123"))
        );
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/dashboard");
        request.setRemoteAddr("192.168.0.10");

        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void preservesExistingAuthentication() throws ServletException, IOException {
        LocalDevAuthAutoLoginFilter filter = new LocalDevAuthAutoLoginFilter(
                new LocalDevAuthProperties(true, "localdev@errly.local", "secret123"),
                new LocalDevAccountCatalog(new LocalDevAuthProperties(true, "localdev@errly.local", "secret123"))
        );
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("real-user@example.com", null)
        );
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/dashboard");
        request.setRemoteAddr("127.0.0.1");

        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

        assertThat(SecurityContextHolder.getContext().getAuthentication().getName())
                .isEqualTo("real-user@example.com");
    }

    @Test
    void usesSessionSelectedDevAccountWhenPresent() throws ServletException, IOException {
        LocalDevAuthAutoLoginFilter filter = new LocalDevAuthAutoLoginFilter(
                new LocalDevAuthProperties(true, "localdev@errly.local", "secret123"),
                new LocalDevAccountCatalog(new LocalDevAuthProperties(true, "localdev@errly.local", "secret123"))
        );
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/dashboard");
        request.setRemoteAddr("127.0.0.1");
        request.getSession(true).setAttribute(LocalDevAuthAutoLoginFilter.SESSION_EMAIL_KEY, "localdev-free@errly.local");

        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNotNull();
        assertThat(SecurityContextHolder.getContext().getAuthentication().getName())
                .isEqualTo("localdev-free@errly.local");
    }
}

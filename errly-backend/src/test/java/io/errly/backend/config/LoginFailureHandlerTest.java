package io.errly.backend.config;

import jakarta.servlet.ServletException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;

class LoginFailureHandlerTest {

    private final LoginFailureHandler handler = new LoginFailureHandler();

    @Test
    void redirectsWithEmailNotFoundWhenUsernameIsMissing() throws Exception {
        MockHttpServletResponse response = authenticateFailure(new UsernameNotFoundException("missing"));

        assertThat(response.getRedirectedUrl()).isEqualTo("/auth/login?error=email_not_found");
    }

    @Test
    void redirectsWithGenericErrorForWrongPassword() throws Exception {
        MockHttpServletResponse response = authenticateFailure(new BadCredentialsException("wrong password"));

        assertThat(response.getRedirectedUrl()).isEqualTo("/auth/login?error=bad_credentials");
    }

    private MockHttpServletResponse authenticateFailure(AuthenticationException exception) throws IOException, ServletException {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/auth/login");
        MockHttpServletResponse response = new MockHttpServletResponse();
        handler.onAuthenticationFailure(request, response, exception);
        return response;
    }
}

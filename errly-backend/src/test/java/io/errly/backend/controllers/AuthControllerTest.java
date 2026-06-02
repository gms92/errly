package io.errly.backend.controllers;

import io.errly.backend.application.usecase.auth.RegisterUserUseCase;
import io.errly.backend.application.usecase.auth.RequestPasswordResetUseCase;
import io.errly.backend.application.usecase.auth.ResetPasswordUseCase;
import io.errly.backend.config.RateLimitingConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {AuthController.class, LoginPageController.class}, excludeAutoConfiguration = UserDetailsServiceAutoConfiguration.class)
@Import(AuthControllerTest.TestSecurityConfig.class)
class AuthControllerTest {

    @TestConfiguration
    @EnableWebSecurity
    static class TestSecurityConfig {
        @Bean
        SecurityFilterChain testFilterChain(HttpSecurity http) throws Exception {
            http.csrf(csrf -> csrf.disable())
                    .authorizeHttpRequests(auth -> auth.anyRequest().permitAll());
            return http.build();
        }
    }

    @Autowired
    MockMvc mockMvc;

    @MockBean
    RegisterUserUseCase registerUseCase;

    @MockBean
    RequestPasswordResetUseCase requestPasswordResetUseCase;

    @MockBean
    ResetPasswordUseCase resetPasswordUseCase;

    @MockBean
    RateLimitingConfig rateLimitingConfig;

    @Test
    void loginPageShowsFooterLinks() throws Exception {
        mockMvc.perform(get("/auth/login"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
    }

    @Test
    void publicLoginPageShowsFooterLinks() throws Exception {
        mockMvc.perform(get("/login"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Forgot your password?")))
                .andExpect(content().string(containsString("toggle-password")))
                .andExpect(content().string(containsString("input[type=\"text\"]")))
                .andExpect(content().string(containsString("overflow-y: auto")))
                .andExpect(content().string(containsString("class=\"page-shell\"")))
                .andExpect(content().string(containsString("class=\"card\"")))
                .andExpect(content().string(containsString("href=\"/docs\"")))
                .andExpect(content().string(containsString("href=\"/contact\"")))
                .andExpect(content().string(containsString("href=\"/privacy\"")))
                .andExpect(content().string(containsString("href=\"/terms\"")));
    }

    @Test
    void loginPageUsesHighContrastFormStyles() throws Exception {
        mockMvc.perform(get("/login"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("--surface:   #141922;")))
                .andExpect(content().string(containsString("--border:    rgba(255,255,255,0.16);")))
                .andExpect(content().string(containsString("--text-muted:#cbd5e1;")))
                .andExpect(content().string(containsString("background: rgba(255,255,255,0.08);")))
                .andExpect(content().string(containsString("color: rgba(232,234,240,0.82);")))
                .andExpect(content().string(containsString("box-shadow: 0 24px 80px rgba(0,0,0,0.32);")));
    }

    @Test
    void loginPageClosesThePageShellBeforeScripts() throws Exception {
        mockMvc.perform(get("/login"))
                .andExpect(status().isOk())
                .andExpect(content().string(matchesPattern("(?s).*<div class=\"card-footer\">.*?</div>\\s*</div>\\s*</div>\\s*<script>.*")));
    }

    @Test
    void registerPageShowsLegalLinksAndConsentCopy() throws Exception {
        mockMvc.perform(get("/auth/register"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"/docs\"")))
                .andExpect(content().string(containsString("href=\"/contact\"")))
                .andExpect(content().string(containsString("href=\"/privacy\"")))
                .andExpect(content().string(containsString("href=\"/terms\"")))
                .andExpect(content().string(containsString("href=\"/cookies\"")))
                .andExpect(content().string(containsString("By creating an account")));
    }

    @Test
    void forgotPasswordPageShowsResetForm() throws Exception {
        mockMvc.perform(get("/auth/forgot-password"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Reset your password")))
                .andExpect(content().string(containsString("name=\"email\"")));
    }

    @Test
    void resetPasswordPageShowsTokenAndPasswordFields() throws Exception {
        mockMvc.perform(get("/auth/reset-password").param("token", "token-123"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("name=\"token\"")))
                .andExpect(content().string(containsString("value=\"token-123\"")))
                .andExpect(content().string(containsString("name=\"password\"")));
    }

    @Test
    void loginPageShowsEmailNotFoundMessage() throws Exception {
        mockMvc.perform(get("/login").param("error", "email_not_found"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Email does not exist")));
    }

    @Test
    void loginPageKeepsGenericMessageForWrongPassword() throws Exception {
        mockMvc.perform(get("/login").param("error", "bad_credentials"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Invalid email or password")));
    }

    @Test
    void loginPageShowsSignedOutMessage() throws Exception {
        mockMvc.perform(get("/login").param("logout", "true"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Signed out successfully.")));
    }
}

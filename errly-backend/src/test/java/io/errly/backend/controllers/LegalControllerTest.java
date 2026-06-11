package io.errly.backend.controllers;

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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@WebMvcTest(
        controllers = LegalController.class,
        excludeAutoConfiguration = UserDetailsServiceAutoConfiguration.class,
        properties = {
                "app.privacy-contact-email=legal@example.com",
                "app.base-url=http://178.105.37.170:8080"
        }
)
@Import(LegalControllerTest.TestSecurityConfig.class)
class LegalControllerTest {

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
    RateLimitingConfig rateLimitingConfig;

    @Test
    void privacyPageIsPublic() throws Exception {
        mockMvc.perform(get("/privacy"))
                .andExpect(status().isOk())
                .andExpect(view().name("legal/privacy"))
                .andExpect(content().string(containsString("Privacy Policy")))
                .andExpect(content().string(containsString("OpenAI")))
                .andExpect(content().string(containsString("Telegram")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("Send alerts by email, Slack, and Discord."))))
                .andExpect(content().string(containsString("legal@example.com")));
    }

    @Test
    void cookiesPageIsPublic() throws Exception {
        mockMvc.perform(get("/cookies"))
                .andExpect(status().isOk())
                .andExpect(view().name("legal/cookies"))
                .andExpect(content().string(containsString("Cookie Policy")))
                .andExpect(content().string(containsString("strictly necessary cookies")));
    }

    @Test
    void termsPageIsPublic() throws Exception {
        mockMvc.perform(get("/terms"))
                .andExpect(status().isOk())
                .andExpect(view().name("legal/terms"))
                .andExpect(content().string(containsString("Terms of Use")))
                .andExpect(content().string(containsString("error monitoring")));
    }

    @Test
    void lgpdPageIsPublic() throws Exception {
        mockMvc.perform(get("/lgpd"))
                .andExpect(status().isOk())
                .andExpect(view().name("legal/lgpd"))
                .andExpect(content().string(containsString("Privacy Contact")))
                .andExpect(content().string(containsString("legal@example.com")));
    }

    @Test
    void docsPageIsPublic() throws Exception {
        mockMvc.perform(get("/docs"))
                .andExpect(status().isOk())
                .andExpect(view().name("public/docs"))
                .andExpect(content().string(containsString("Errly Docs for Java and Spring environments.")))
                .andExpect(content().string(containsString("Spring Boot 2, 3, and plain Java")))
                .andExpect(content().string(containsString("&lt;artifactId&gt;errly-spring-boot3&lt;/artifactId&gt;")))
                .andExpect(content().string(containsString("@EnableErrly")))
                .andExpect(content().string(containsString("Configuration")))
                .andExpect(content().string(containsString("ErrorSender errly")))
                .andExpect(content().string(containsString("http://178.105.37.170:8080/errors")))
                .andExpect(content().string(containsString("Configure Telegram, Slack, and Discord alerts")))
                .andExpect(content().string(containsString("Telegram alerts")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("Email alerts"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("Configure email, Slack, and Discord alerts"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("https://api.errly.io/errors"))));
    }

    @Test
    void contactPageIsPublic() throws Exception {
        mockMvc.perform(get("/contact"))
                .andExpect(status().isOk())
                .andExpect(view().name("public/contact"))
                .andExpect(content().string(containsString("Support and Contact")))
                .andExpect(content().string(containsString("legal@example.com")));
    }
}

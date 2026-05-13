package io.errly.backend.controllers;

import io.errly.backend.config.RateLimitingConfig;
import io.errly.backend.domain.Plan;
import io.errly.backend.domain.Subscription;
import io.errly.backend.domain.port.SubscriptionRepositoryPort;
import io.errly.backend.domain.port.UserRepositoryPort;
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
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.Optional;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@WebMvcTest(controllers = UpgradeController.class, excludeAutoConfiguration = UserDetailsServiceAutoConfiguration.class)
@Import(UpgradeControllerTest.TestSecurityConfig.class)
class UpgradeControllerTest {

    @TestConfiguration
    @EnableWebSecurity
    static class TestSecurityConfig {
        @Bean
        SecurityFilterChain testFilterChain(HttpSecurity http) throws Exception {
            http.csrf(csrf -> csrf.disable())
                    .authorizeHttpRequests(auth -> auth.anyRequest().authenticated());
            return http.build();
        }
    }

    @Autowired
    MockMvc mockMvc;

    @MockBean
    UserRepositoryPort userRepo;

    @MockBean
    SubscriptionRepositoryPort subscriptionRepo;

    @MockBean
    RateLimitingConfig rateLimitingConfig;

    @Test
    @WithMockUser(username = "user@example.com")
    void upgradePageHighlightsLockedFreeFeatures() throws Exception {
        when(userRepo.findByEmail("user@example.com")).thenReturn(Optional.of(user("user-1", "user@example.com")));
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(subscription(Plan.FREE, "user-1")));

        mockMvc.perform(get("/upgrade"))
                .andExpect(status().isOk())
                .andExpect(view().name("upgrade"))
                .andExpect(content().string(containsString("Upgrade to errly Pro")))
                .andExpect(content().string(containsString("Current plan")))
                .andExpect(content().string(containsString("errly Free")))
                .andExpect(content().string(containsString("errly Pro")))
                .andExpect(content().string(containsString("12 USD/month")))
                .andExpect(content().string(containsString("for ")))
                .andExpect(content().string(containsString("7-day retention for new errors")))
                .andExpect(content().string(containsString("Smarter monitoring with AI context, faster diagnosis, and alerts where your team works.")))
                .andExpect(content().string(containsString("AI analysis")))
                .andExpect(content().string(containsString("Ready-to-use agent prompt")))
                .andExpect(content().string(containsString("Every AI analysis")))
                .andExpect(content().string(containsString("includes a prompt your team can drop into an AI agent to move from diagnosis to fix faster.")))
                .andExpect(content().string(containsString("Slack alerts")))
                .andExpect(content().string(containsString("Discord alerts")))
                .andExpect(content().string(containsString("active projects")));
    }

    private io.errly.backend.domain.User user(String id, String email) {
        io.errly.backend.domain.User user = new io.errly.backend.domain.User();
        user.setEmail(email);
        try {
            var field = io.errly.backend.domain.User.class.getDeclaredField("id");
            field.setAccessible(true);
            field.set(user, id);
            return user;
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private Subscription subscription(Plan plan, String userId) {
        Subscription subscription = new Subscription();
        subscription.setUserId(userId);
        subscription.setPlan(plan);
        subscription.setBillingAnchorDay(1);
        subscription.setCurrentPeriodStart(LocalDate.now());
        subscription.setCurrentPeriodEnd(LocalDate.now().plusMonths(1));
        return subscription;
    }
}

package io.errly.backend.controllers;

import io.errly.backend.config.RateLimitingConfig;
import io.errly.backend.application.usecase.billing.GetProBetaStatusUseCase;
import io.errly.backend.domain.Plan;
import io.errly.backend.domain.Subscription;
import io.errly.backend.domain.port.ProWaitlistRepositoryPort;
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
import static org.hamcrest.Matchers.not;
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
    GetProBetaStatusUseCase getProBetaStatusUseCase;

    @MockBean
    ProWaitlistRepositoryPort proWaitlistRepositoryPort;

    @MockBean
    RateLimitingConfig rateLimitingConfig;

    @Test
    @WithMockUser(username = "user@example.com")
    void upgradePageHighlightsLockedFreeFeatures() throws Exception {
        when(userRepo.findByEmail("user@example.com")).thenReturn(Optional.of(UpgradeControllerTestHelper.user("user-1", "user@example.com")));
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(subscription(Plan.FREE, "user-1")));
        when(getProBetaStatusUseCase.execute()).thenReturn(new GetProBetaStatusUseCase.Output(20, 0, false, 20));
        when(proWaitlistRepositoryPort.findByUserId("user-1")).thenReturn(Optional.empty());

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
                .andExpect(content().string(containsString("Telegram alerts")))
                .andExpect(content().string(containsString("Slack alerts")))
                .andExpect(content().string(containsString("Discord alerts")))
                .andExpect(content().string(not(containsString("Email alerts"))))
                .andExpect(content().string(not(containsString("email alerts"))))
                .andExpect(content().string(containsString("active projects")));
    }

    @Test
    @WithMockUser(username = "user@example.com")
    void upgradePageShowsManageBillingForStripeManagedProPlan() throws Exception {
        when(userRepo.findByEmail("user@example.com")).thenReturn(Optional.of(UpgradeControllerTestHelper.user("user-1", "user@example.com")));
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(stripeManagedSubscription("user-1")));
        when(getProBetaStatusUseCase.execute()).thenReturn(new GetProBetaStatusUseCase.Output(20, 1, false, 19));
        when(proWaitlistRepositoryPort.findByUserId("user-1")).thenReturn(Optional.empty());

        mockMvc.perform(get("/upgrade"))
                .andExpect(status().isOk())
                .andExpect(view().name("upgrade"))
                .andExpect(content().string(containsString("You are already on errly Pro.")))
                .andExpect(content().string(containsString("Manage billing")))
                .andExpect(content().string(containsString("href=\"/account/billing\"")))
                .andExpect(content().string(not(containsString("href=\"/upgrade/checkout\""))));
    }

    @Test
    @WithMockUser(username = "user@example.com")
    void upgradePageShowsClosedBetaWaitlistWhenCapacityIsFull() throws Exception {
        when(userRepo.findByEmail("user@example.com")).thenReturn(Optional.of(UpgradeControllerTestHelper.user("user-1", "user@example.com")));
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(subscription(Plan.FREE, "user-1")));
        when(getProBetaStatusUseCase.execute()).thenReturn(new GetProBetaStatusUseCase.Output(20, 20, true, 0));
        when(proWaitlistRepositoryPort.findByUserId("user-1")).thenReturn(Optional.empty());

        mockMvc.perform(get("/upgrade"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("closed beta")))
                .andExpect(content().string(containsString("errly Pro is in a temporary closed beta for testing. Free stays available, and new Pro spots should reopen soon.")))
                .andExpect(content().string(containsString("Join the waitlist")))
                .andExpect(content().string(containsString("hero-beta-note")))
                .andExpect(content().string(not(containsString("href=\"/upgrade/checkout\""))));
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

    private Subscription stripeManagedSubscription(String userId) {
        Subscription subscription = subscription(Plan.PRO, userId);
        subscription.setPaymentProvider("stripe");
        subscription.setExternalSubscriptionId("sub_123");
        return subscription;
    }
}

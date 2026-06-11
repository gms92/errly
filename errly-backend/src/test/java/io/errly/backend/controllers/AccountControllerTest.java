package io.errly.backend.controllers;

import io.errly.backend.application.usecase.account.DeleteAccountUseCase;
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
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = AccountController.class, excludeAutoConfiguration = UserDetailsServiceAutoConfiguration.class)
@Import(AccountControllerTest.TestSecurityConfig.class)
class AccountControllerTest {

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
    DeleteAccountUseCase deleteAccountUseCase;

    @MockBean
    UserRepositoryPort userRepo;

    @MockBean
    SubscriptionRepositoryPort subscriptionRepo;

    @MockBean
    RateLimitingConfig rateLimitingConfig;

    @Test
    @WithMockUser(username = "user@example.com")
    void settingsPageHidesManageBillingWhenPaidPlanIsNotLinkedToStripe() throws Exception {
        when(userRepo.findByEmail("user@example.com")).thenReturn(Optional.of(UpgradeControllerTestHelper.user("user-1", "user@example.com")));
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(proSubscriptionWithoutStripeLink("user-1")));

        mockMvc.perform(get("/account/settings"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Billing setup is not linked to Stripe yet.")))
                .andExpect(content().string(containsString("href=\"/docs\"")))
                .andExpect(content().string(containsString("href=\"/contact\"")))
                .andExpect(content().string(containsString("action=\"/auth/logout\"")))
                .andExpect(content().string(containsString("method=\"post\"")))
                .andExpect(content().string(not(containsString("href=\"/auth/logout\""))))
                .andExpect(content().string(not(containsString("href=\"/account/billing\""))));
    }

    @Test
    @WithMockUser(username = "user@example.com")
    void settingsPageShowsScheduledCancellationDateForStripeManagedProPlan() throws Exception {
        when(userRepo.findByEmail("user@example.com")).thenReturn(Optional.of(UpgradeControllerTestHelper.user("user-1", "user@example.com")));
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(proSubscriptionScheduledToEnd("user-1")));

        mockMvc.perform(get("/account/settings"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Your Pro plan will end on")))
                .andExpect(content().string(containsString("2026-07-10")))
                .andExpect(content().string(containsString("href=\"/account/billing\"")));
    }

    private Subscription proSubscriptionWithoutStripeLink(String userId) {
        Subscription subscription = new Subscription();
        subscription.setUserId(userId);
        subscription.setPlan(Plan.PRO);
        subscription.setBillingAnchorDay(1);
        subscription.setCurrentPeriodStart(LocalDate.now());
        subscription.setCurrentPeriodEnd(LocalDate.now().plusMonths(1));
        return subscription;
    }

    private Subscription proSubscriptionScheduledToEnd(String userId) {
        Subscription subscription = proSubscriptionWithoutStripeLink(userId);
        subscription.setPaymentProvider("stripe");
        subscription.setExternalSubscriptionId("sub_123");
        subscription.setCancelAtPeriodEnd(true);
        subscription.setScheduledCancelAt(LocalDate.of(2026, 7, 10));
        return subscription;
    }
}

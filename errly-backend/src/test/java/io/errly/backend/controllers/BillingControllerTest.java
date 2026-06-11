package io.errly.backend.controllers;

import io.errly.backend.application.usecase.billing.CreateStripeCheckoutSessionUseCase;
import io.errly.backend.application.usecase.billing.CreateStripeCustomerPortalSessionUseCase;
import io.errly.backend.application.usecase.billing.HandleStripeWebhookUseCase;
import io.errly.backend.application.usecase.billing.JoinProWaitlistUseCase;
import io.errly.backend.application.usecase.billing.ProBetaFullException;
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
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = BillingController.class, excludeAutoConfiguration = UserDetailsServiceAutoConfiguration.class)
@Import(BillingControllerTest.TestSecurityConfig.class)
class BillingControllerTest {

    @TestConfiguration
    @EnableWebSecurity
    static class TestSecurityConfig {
        @Bean
        SecurityFilterChain testFilterChain(HttpSecurity http) throws Exception {
            http.csrf(csrf -> csrf.disable())
                    .authorizeHttpRequests(auth -> auth
                            .requestMatchers("/billing/stripe/webhook").permitAll()
                            .anyRequest().authenticated());
            return http.build();
        }
    }

    @Autowired
    MockMvc mockMvc;

    @MockBean
    CreateStripeCheckoutSessionUseCase createStripeCheckoutSessionUseCase;

    @MockBean
    CreateStripeCustomerPortalSessionUseCase createStripeCustomerPortalSessionUseCase;

    @MockBean
    HandleStripeWebhookUseCase handleStripeWebhookUseCase;

    @MockBean
    JoinProWaitlistUseCase joinProWaitlistUseCase;

    @MockBean
    RateLimitingConfig rateLimitingConfig;

    @Test
    @WithMockUser(username = "user@example.com")
    void upgradeCheckoutRedirectsToStripeHostedCheckout() throws Exception {
        when(createStripeCheckoutSessionUseCase.execute(any()))
                .thenReturn(new CreateStripeCheckoutSessionUseCase.Output("https://checkout.stripe.test/session_123"));

        mockMvc.perform(get("/upgrade/checkout"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("https://checkout.stripe.test/session_123"));
    }

    @Test
    @WithMockUser(username = "user@example.com")
    void billingPortalRedirectsToStripeCustomerPortal() throws Exception {
        when(createStripeCustomerPortalSessionUseCase.execute(any()))
                .thenReturn(new CreateStripeCustomerPortalSessionUseCase.Output("https://billing.stripe.test/session_123"));

        mockMvc.perform(get("/account/billing"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("https://billing.stripe.test/session_123"));
    }

    @Test
    @WithMockUser(username = "user@example.com")
    void upgradeCheckoutRedirectsBackToUpgradeWhenBillingIsAlreadyActive() throws Exception {
        when(createStripeCheckoutSessionUseCase.execute(any()))
                .thenThrow(new IllegalStateException("User already has an active Stripe subscription"));

        mockMvc.perform(get("/upgrade/checkout"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/upgrade?billing=already-active"));
    }

    @Test
    @WithMockUser(username = "user@example.com")
    void billingPortalRedirectsBackToAccountWhenBillingIsUnavailable() throws Exception {
        when(createStripeCustomerPortalSessionUseCase.execute(any()))
                .thenThrow(new IllegalStateException("No Stripe subscription linked to this account"));

        mockMvc.perform(get("/account/billing"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/account/settings?billing=unavailable"));
    }

    @Test
    @WithMockUser(username = "user@example.com")
    void waitlistSubmissionRedirectsBackWithSuccessFlag() throws Exception {
        when(joinProWaitlistUseCase.execute(any())).thenReturn(new JoinProWaitlistUseCase.Output(false));

        mockMvc.perform(post("/upgrade/waitlist"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/upgrade?waitlist=joined"));
    }

    @Test
    @WithMockUser(username = "user@example.com")
    void upgradeCheckoutRedirectsToClosedBetaStateWhenCapacityIsFull() throws Exception {
        when(createStripeCheckoutSessionUseCase.execute(any())).thenThrow(new ProBetaFullException());

        mockMvc.perform(get("/upgrade/checkout"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/upgrade?billing=beta-full"));
    }

    @Test
    void webhookEndpointAcceptsRawPayloadAndDelegatesToUseCase() throws Exception {
        mockMvc.perform(post("/billing/stripe/webhook")
                        .header("Stripe-Signature", "t=123,v1=abc")
                        .contentType("application/json")
                        .content("{\"type\":\"customer.subscription.updated\"}"))
                .andExpect(status().isOk());

        verify(handleStripeWebhookUseCase).execute(new HandleStripeWebhookUseCase.Input(
                "{\"type\":\"customer.subscription.updated\"}",
                "t=123,v1=abc"
        ));
    }

    @Test
    void webhookEndpointReturnsBadRequestWhenPayloadIsRejected() throws Exception {
        doThrow(new IllegalArgumentException("Invalid Stripe webhook signature"))
                .when(handleStripeWebhookUseCase).execute(any());

        mockMvc.perform(post("/billing/stripe/webhook")
                        .header("Stripe-Signature", "t=123,v1=abc")
                        .contentType("application/json")
                        .content("{\"type\":\"customer.subscription.updated\"}"))
                .andExpect(status().isBadRequest());
    }
}

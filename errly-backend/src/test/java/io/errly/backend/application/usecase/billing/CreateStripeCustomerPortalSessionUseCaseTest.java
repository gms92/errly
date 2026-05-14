package io.errly.backend.application.usecase.billing;

import io.errly.backend.domain.Plan;
import io.errly.backend.domain.Subscription;
import io.errly.backend.domain.port.SubscriptionRepositoryPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import io.errly.backend.infrastructure.stripe.StripeApiClient;
import io.errly.backend.infrastructure.stripe.StripeProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CreateStripeCustomerPortalSessionUseCaseTest {

    UserRepositoryPort userRepo;
    SubscriptionRepositoryPort subscriptionRepo;
    StripeApiClient stripeApiClient;
    CreateStripeCustomerPortalSessionUseCase useCase;

    @BeforeEach
    void setUp() {
        userRepo = mock(UserRepositoryPort.class);
        subscriptionRepo = mock(SubscriptionRepositoryPort.class);
        stripeApiClient = mock(StripeApiClient.class);
        StripeProperties properties = new StripeProperties(
                true,
                "https://api.stripe.com",
                "sk_test_123",
                "whsec_123",
                "price_pro_monthly",
                "http://localhost:8080/upgrade?checkout=success",
                "http://localhost:8080/upgrade?checkout=cancelled",
                "http://localhost:8080/account/settings"
        );
        useCase = new CreateStripeCustomerPortalSessionUseCase(userRepo, subscriptionRepo, stripeApiClient, properties);
    }

    @Test
    void createsPortalSessionFromStoredStripeSubscription() {
        when(userRepo.findByEmail("user@example.com")).thenReturn(Optional.of(CreateStripeCheckoutSessionUseCaseTestHelper.user("user-1", "user@example.com")));
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(subscription("sub_123")));
        when(stripeApiClient.retrieveSubscription("sub_123")).thenReturn(new StripeApiClient.SubscriptionDetails(
                "sub_123",
                "cus_123",
                "active",
                1715587200L,
                1718179200L,
                "user-1"
        ));
        when(stripeApiClient.createCustomerPortalSession(any())).thenReturn(new StripeApiClient.CustomerPortalSession(
                "https://billing.stripe.test/session_123"
        ));

        var output = useCase.execute(new CreateStripeCustomerPortalSessionUseCase.Input("user@example.com"));

        assertThat(output.url()).isEqualTo("https://billing.stripe.test/session_123");
        verify(stripeApiClient).createCustomerPortalSession(new StripeApiClient.CreateCustomerPortalSessionInput(
                "cus_123",
                "http://localhost:8080/account/settings"
        ));
    }

    private Subscription subscription(String externalSubscriptionId) {
        Subscription subscription = new Subscription();
        subscription.setPlan(Plan.PRO);
        subscription.setExternalSubscriptionId(externalSubscriptionId);
        subscription.setPaymentProvider("stripe");
        return subscription;
    }
}

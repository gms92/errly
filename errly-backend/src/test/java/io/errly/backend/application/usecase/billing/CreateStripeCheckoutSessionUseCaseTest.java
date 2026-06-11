package io.errly.backend.application.usecase.billing;

import io.errly.backend.domain.User;
import io.errly.backend.domain.Plan;
import io.errly.backend.domain.Subscription;
import io.errly.backend.domain.SubscriptionStatus;
import io.errly.backend.domain.port.SubscriptionRepositoryPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import io.errly.backend.infrastructure.stripe.StripeApiClient;
import io.errly.backend.infrastructure.stripe.StripeProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CreateStripeCheckoutSessionUseCaseTest {

    UserRepositoryPort userRepo;
    SubscriptionRepositoryPort subscriptionRepo;
    StripeApiClient stripeApiClient;
    GetProBetaStatusUseCase getProBetaStatusUseCase;
    CreateStripeCheckoutSessionUseCase useCase;

    @BeforeEach
    void setUp() {
        userRepo = mock(UserRepositoryPort.class);
        subscriptionRepo = mock(SubscriptionRepositoryPort.class);
        stripeApiClient = mock(StripeApiClient.class);
        getProBetaStatusUseCase = mock(GetProBetaStatusUseCase.class);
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
        useCase = new CreateStripeCheckoutSessionUseCase(
                userRepo,
                subscriptionRepo,
                stripeApiClient,
                properties,
                getProBetaStatusUseCase
        );
        when(getProBetaStatusUseCase.execute()).thenReturn(new GetProBetaStatusUseCase.Output(20, 0, false, 20));
    }

    @Test
    void createsCheckoutSessionForAuthenticatedUser() {
        when(userRepo.findByEmail("user@example.com")).thenReturn(Optional.of(user("user-1", "user@example.com")));
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(freeSubscription("user-1")));
        when(stripeApiClient.createCheckoutSession(any())).thenReturn(new StripeApiClient.CheckoutSession(
                "cs_test_123",
                "https://checkout.stripe.test/session_123"
        ));

        var output = useCase.execute(new CreateStripeCheckoutSessionUseCase.Input("user@example.com"));

        assertThat(output.url()).isEqualTo("https://checkout.stripe.test/session_123");
        verify(stripeApiClient).createCheckoutSession(new StripeApiClient.CreateCheckoutSessionInput(
                "price_pro_monthly",
                "http://localhost:8080/upgrade?checkout=success",
                "http://localhost:8080/upgrade?checkout=cancelled",
                "user-1",
                "user@example.com"
        ));
    }

    @Test
    void rejectsCheckoutWhenUserAlreadyHasStripeManagedPaidSubscription() {
        when(userRepo.findByEmail("user@example.com")).thenReturn(Optional.of(user("user-1", "user@example.com")));
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(stripeManagedProSubscription("user-1")));

        assertThatThrownBy(() -> useCase.execute(new CreateStripeCheckoutSessionUseCase.Input("user@example.com")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("already has an active Stripe subscription");

        verify(stripeApiClient, never()).createCheckoutSession(any());
    }

    @Test
    void rejectsCheckoutWhenProBetaIsFull() {
        when(userRepo.findByEmail("user@example.com")).thenReturn(Optional.of(user("user-1", "user@example.com")));
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(freeSubscription("user-1")));
        when(getProBetaStatusUseCase.execute()).thenReturn(new GetProBetaStatusUseCase.Output(20, 20, true, 0));

        assertThatThrownBy(() -> useCase.execute(new CreateStripeCheckoutSessionUseCase.Input("user@example.com")))
                .isInstanceOf(ProBetaFullException.class)
                .hasMessageContaining("Pro closed beta is full");

        verify(stripeApiClient, never()).createCheckoutSession(any());
    }

    private User user(String id, String email) {
        User user = new User();
        user.setEmail(email);
        try {
            var field = User.class.getDeclaredField("id");
            field.setAccessible(true);
            field.set(user, id);
            return user;
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private Subscription freeSubscription(String userId) {
        Subscription subscription = new Subscription();
        subscription.setUserId(userId);
        subscription.setPlan(Plan.FREE);
        subscription.setStatus(SubscriptionStatus.ACTIVE);
        subscription.setBillingAnchorDay(1);
        subscription.setCurrentPeriodStart(LocalDate.now());
        subscription.setCurrentPeriodEnd(LocalDate.now().plusMonths(1));
        return subscription;
    }

    private Subscription stripeManagedProSubscription(String userId) {
        Subscription subscription = freeSubscription(userId);
        subscription.setPlan(Plan.PRO);
        subscription.setPaymentProvider("stripe");
        subscription.setExternalSubscriptionId("sub_123");
        return subscription;
    }
}

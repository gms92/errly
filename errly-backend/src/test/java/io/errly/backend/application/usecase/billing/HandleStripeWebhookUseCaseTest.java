package io.errly.backend.application.usecase.billing;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.errly.backend.domain.Plan;
import io.errly.backend.domain.Subscription;
import io.errly.backend.domain.SubscriptionStatus;
import io.errly.backend.domain.port.SubscriptionRepositoryPort;
import io.errly.backend.infrastructure.stripe.StripeProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class HandleStripeWebhookUseCaseTest {

    SubscriptionRepositoryPort subscriptionRepo;
    HandleStripeWebhookUseCase useCase;

    @BeforeEach
    void setUp() {
        subscriptionRepo = mock(SubscriptionRepositoryPort.class);
        StripeProperties properties = new StripeProperties(
                true,
                "https://api.stripe.com",
                "sk_test_123",
                "whsec_test_123",
                "price_pro_monthly",
                "http://localhost:8080/upgrade?checkout=success",
                "http://localhost:8080/upgrade?checkout=cancelled",
                "http://localhost:8080/account/settings"
        );
        useCase = new HandleStripeWebhookUseCase(subscriptionRepo, new ObjectMapper(), properties);
        when(subscriptionRepo.save(argThat(saved -> true))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void upgradesSubscriptionToProWhenStripeSendsActiveSubscriptionEvent() throws Exception {
        Subscription subscription = new Subscription();
        subscription.setUserId("user-1");
        subscription.setPlan(Plan.FREE);
        subscription.setStatus(SubscriptionStatus.ACTIVE);
        subscription.setBillingAnchorDay(1);
        subscription.setCurrentPeriodStart(LocalDate.now(ZoneOffset.UTC));
        subscription.setCurrentPeriodEnd(LocalDate.now(ZoneOffset.UTC).plusMonths(1));
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(subscription));

        String payload = """
                {
                  "type": "customer.subscription.updated",
                  "data": {
                    "object": {
                      "id": "sub_123",
                      "status": "active",
                      "current_period_start": 1715587200,
                      "current_period_end": 1718179200,
                      "metadata": {
                        "userId": "user-1"
                      }
                    }
                  }
                }
                """;

        useCase.execute(new HandleStripeWebhookUseCase.Input(payload, signedHeader(payload)));

        verify(subscriptionRepo).save(argThat(saved ->
                saved.getPlan() == Plan.PRO
                        && saved.getStatus() == SubscriptionStatus.ACTIVE
                        && "stripe".equals(saved.getPaymentProvider())
                        && "sub_123".equals(saved.getExternalSubscriptionId())
                        && LocalDate.of(2024, 5, 13).equals(saved.getCurrentPeriodStart())
                        && LocalDate.of(2024, 6, 12).equals(saved.getCurrentPeriodEnd())
        ));
    }

    @Test
    void downgradesSubscriptionWhenStripeSendsDeletedEvent() throws Exception {
        Subscription subscription = new Subscription();
        subscription.setUserId("user-1");
        subscription.setPlan(Plan.PRO);
        subscription.setStatus(SubscriptionStatus.ACTIVE);
        subscription.setExternalSubscriptionId("sub_123");
        subscription.setBillingAnchorDay(1);
        subscription.setCurrentPeriodStart(LocalDate.now(ZoneOffset.UTC));
        subscription.setCurrentPeriodEnd(LocalDate.now(ZoneOffset.UTC).plusMonths(1));
        when(subscriptionRepo.findByExternalSubscriptionId("sub_123")).thenReturn(Optional.of(subscription));

        String payload = """
                {
                  "type": "customer.subscription.deleted",
                  "data": {
                    "object": {
                      "id": "sub_123",
                      "status": "canceled",
                      "current_period_start": 1715587200,
                      "current_period_end": 1718179200,
                      "metadata": {}
                    }
                  }
                }
                """;

        useCase.execute(new HandleStripeWebhookUseCase.Input(payload, signedHeader(payload)));

        verify(subscriptionRepo).save(argThat(saved ->
                saved.getPlan() == Plan.FREE
                        && saved.getStatus() == SubscriptionStatus.CANCELED
                        && !saved.isCancelAtPeriodEnd()
                        && saved.getScheduledCancelAt() == null
                        && "sub_123".equals(saved.getExternalSubscriptionId())
        ));
    }

    @Test
    void storesScheduledCancellationWhenStripeMarksCancelAtPeriodEnd() throws Exception {
        Subscription subscription = subscription("user-1", Plan.PRO, SubscriptionStatus.ACTIVE);
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(subscription));

        String payload = """
                {
                  "type": "customer.subscription.updated",
                  "data": {
                    "object": {
                      "id": "sub_123",
                      "status": "active",
                      "cancel_at_period_end": true,
                      "current_period_start": 1715587200,
                      "current_period_end": 1718179200,
                      "metadata": {
                        "userId": "user-1"
                      }
                    }
                  }
                }
                """;

        useCase.execute(new HandleStripeWebhookUseCase.Input(payload, signedHeader(payload)));

        verify(subscriptionRepo).save(argThat(saved ->
                saved.isCancelAtPeriodEnd()
                        && LocalDate.of(2024, 6, 12).equals(saved.getScheduledCancelAt())
        ));
    }

    private Subscription subscription(String userId, Plan plan, SubscriptionStatus status) {
        Subscription subscription = new Subscription();
        subscription.setUserId(userId);
        subscription.setPlan(plan);
        subscription.setStatus(status);
        subscription.setBillingAnchorDay(1);
        subscription.setCurrentPeriodStart(LocalDate.now(ZoneOffset.UTC));
        subscription.setCurrentPeriodEnd(LocalDate.now(ZoneOffset.UTC).plusMonths(1));
        return subscription;
    }

    private String signedHeader(String payload) throws Exception {
        String timestamp = String.valueOf(Instant.now().getEpochSecond());
        String signedPayload = timestamp + "." + payload;
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec("whsec_test_123".getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        String signature = hex(mac.doFinal(signedPayload.getBytes(StandardCharsets.UTF_8)));
        return "t=" + timestamp + ",v1=" + signature;
    }

    private String hex(byte[] bytes) {
        StringBuilder builder = new StringBuilder(bytes.length * 2);
        for (byte value : bytes) {
            builder.append(String.format("%02x", value));
        }
        return builder.toString();
    }
}

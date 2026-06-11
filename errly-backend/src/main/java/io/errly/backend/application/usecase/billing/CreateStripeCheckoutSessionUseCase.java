package io.errly.backend.application.usecase.billing;

import io.errly.backend.domain.Plan;
import io.errly.backend.domain.Subscription;
import io.errly.backend.domain.SubscriptionStatus;
import io.errly.backend.domain.port.SubscriptionRepositoryPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import io.errly.backend.infrastructure.stripe.StripeApiClient;
import io.errly.backend.infrastructure.stripe.StripeProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class CreateStripeCheckoutSessionUseCase {

    private static final Logger log = LoggerFactory.getLogger(CreateStripeCheckoutSessionUseCase.class);

    public record Input(String userEmail) {}
    public record Output(String url) {}

    private final UserRepositoryPort userRepo;
    private final SubscriptionRepositoryPort subscriptionRepo;
    private final StripeApiClient stripeApiClient;
    private final StripeProperties properties;
    private final GetProBetaStatusUseCase getProBetaStatusUseCase;

    public CreateStripeCheckoutSessionUseCase(UserRepositoryPort userRepo,
                                              SubscriptionRepositoryPort subscriptionRepo,
                                              StripeApiClient stripeApiClient,
                                              StripeProperties properties,
                                              GetProBetaStatusUseCase getProBetaStatusUseCase) {
        this.userRepo = userRepo;
        this.subscriptionRepo = subscriptionRepo;
        this.stripeApiClient = stripeApiClient;
        this.properties = properties;
        this.getProBetaStatusUseCase = getProBetaStatusUseCase;
    }

    public Output execute(Input input) {
        requireConfigured(properties.enabled(), properties.secretKey(), properties.proPriceId());
        var user = userRepo.findByEmail(input.userEmail()).orElseThrow();
        var subscription = subscriptionRepo.findByUserId(user.getId()).orElseThrow();
        log.info("event=billing.checkout.started provider=stripe userId={} currentPlan={}",
                user.getId(), subscription.getPlan());
        ensureCheckoutAllowed(subscription);
        var session = stripeApiClient.createCheckoutSession(new StripeApiClient.CreateCheckoutSessionInput(
                properties.proPriceId(),
                properties.checkoutSuccessUrl(),
                properties.checkoutCancelUrl(),
                user.getId(),
                user.getEmail()
        ));
        log.info("event=billing.checkout.completed provider=stripe userId={} sessionUrlPresent={}",
                user.getId(), session.url() != null && !session.url().isBlank());
        return new Output(session.url());
    }

    private void ensureCheckoutAllowed(Subscription subscription) {
        if (subscription.getPlan() == Plan.PRO && isStripeManaged(subscription)) {
            throw new IllegalStateException("User already has an active Stripe subscription");
        }
        if (subscription.getExternalSubscriptionId() != null
                && !subscription.getExternalSubscriptionId().isBlank()
                && subscription.getStatus() != SubscriptionStatus.CANCELED) {
            throw new IllegalStateException("User already has an active Stripe subscription");
        }
        if (subscription.getPlan() == Plan.FREE && getProBetaStatusUseCase.execute().full()) {
            throw new ProBetaFullException();
        }
    }

    private boolean isStripeManaged(Subscription subscription) {
        return "stripe".equalsIgnoreCase(subscription.getPaymentProvider())
                && subscription.getExternalSubscriptionId() != null
                && !subscription.getExternalSubscriptionId().isBlank();
    }

    private void requireConfigured(boolean enabled, String secretKey, String priceId) {
        if (!enabled || isBlank(secretKey) || isBlank(priceId)) {
            throw new IllegalStateException("Stripe checkout is not configured");
        }
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}

package io.errly.backend.application.usecase.billing;

import io.errly.backend.domain.port.SubscriptionRepositoryPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import io.errly.backend.infrastructure.stripe.StripeApiClient;
import io.errly.backend.infrastructure.stripe.StripeProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class CreateStripeCustomerPortalSessionUseCase {

    private static final Logger log = LoggerFactory.getLogger(CreateStripeCustomerPortalSessionUseCase.class);

    public record Input(String userEmail) {}
    public record Output(String url) {}

    private final UserRepositoryPort userRepo;
    private final SubscriptionRepositoryPort subscriptionRepo;
    private final StripeApiClient stripeApiClient;
    private final StripeProperties properties;

    public CreateStripeCustomerPortalSessionUseCase(UserRepositoryPort userRepo,
                                                    SubscriptionRepositoryPort subscriptionRepo,
                                                    StripeApiClient stripeApiClient,
                                                    StripeProperties properties) {
        this.userRepo = userRepo;
        this.subscriptionRepo = subscriptionRepo;
        this.stripeApiClient = stripeApiClient;
        this.properties = properties;
    }

    public Output execute(Input input) {
        requireConfigured();
        String userId = userRepo.findByEmail(input.userEmail()).orElseThrow().getId();
        var subscription = subscriptionRepo.findByUserId(userId).orElseThrow();
        log.info("event=billing.portal.started provider=stripe userId={} subscriptionPresent={}",
                userId, subscription != null);
        if (!isStripeManaged(subscription)) {
            throw new IllegalStateException("No Stripe subscription linked to this account");
        }

        var stripeSubscription = stripeApiClient.retrieveSubscription(subscription.getExternalSubscriptionId());
        var session = stripeApiClient.createCustomerPortalSession(new StripeApiClient.CreateCustomerPortalSessionInput(
                stripeSubscription.customerId(),
                properties.customerPortalReturnUrl()
        ));
        log.info("event=billing.portal.completed provider=stripe userId={} portalUrlPresent={}",
                userId, session.url() != null && !session.url().isBlank());
        return new Output(session.url());
    }

    private boolean isStripeManaged(io.errly.backend.domain.Subscription subscription) {
        return "stripe".equalsIgnoreCase(subscription.getPaymentProvider())
                && subscription.getExternalSubscriptionId() != null
                && !subscription.getExternalSubscriptionId().isBlank();
    }

    private void requireConfigured() {
        if (!properties.enabled()
                || properties.secretKey() == null || properties.secretKey().isBlank()
                || properties.customerPortalReturnUrl() == null || properties.customerPortalReturnUrl().isBlank()) {
            throw new IllegalStateException("Stripe customer portal is not configured");
        }
    }
}

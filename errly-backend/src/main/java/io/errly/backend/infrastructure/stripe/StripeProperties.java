package io.errly.backend.infrastructure.stripe;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "errly.stripe")
public record StripeProperties(
        boolean enabled,
        String baseUrl,
        String secretKey,
        String webhookSecret,
        String proPriceId,
        String checkoutSuccessUrl,
        String checkoutCancelUrl,
        String customerPortalReturnUrl
) {}

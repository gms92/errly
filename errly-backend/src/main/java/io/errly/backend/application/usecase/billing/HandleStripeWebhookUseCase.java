package io.errly.backend.application.usecase.billing;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.errly.backend.domain.Plan;
import io.errly.backend.domain.Subscription;
import io.errly.backend.domain.SubscriptionStatus;
import io.errly.backend.domain.port.SubscriptionRepositoryPort;
import io.errly.backend.infrastructure.stripe.StripeProperties;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;

@Component
public class HandleStripeWebhookUseCase {

    private static final long SIGNATURE_TOLERANCE_SECONDS = Duration.ofMinutes(5).getSeconds();

    public record Input(String payload, String signatureHeader) {}

    private final SubscriptionRepositoryPort subscriptionRepo;
    private final ObjectMapper objectMapper;
    private final StripeProperties properties;

    public HandleStripeWebhookUseCase(SubscriptionRepositoryPort subscriptionRepo,
                                      ObjectMapper objectMapper,
                                      StripeProperties properties) {
        this.subscriptionRepo = subscriptionRepo;
        this.objectMapper = objectMapper;
        this.properties = properties;
    }

    public void execute(Input input) {
        if (!properties.enabled() || properties.webhookSecret() == null || properties.webhookSecret().isBlank()) {
            throw new IllegalStateException("Stripe webhook is not configured");
        }
        verifySignature(input.payload(), input.signatureHeader());

        JsonNode root = readJson(input.payload());
        String eventType = root.path("type").asText("");
        JsonNode object = root.path("data").path("object");

        if (!eventType.startsWith("customer.subscription.")) {
            return;
        }

        String subscriptionId = object.path("id").asText("");
        String userId = object.path("metadata").path("userId").asText(null);

        Optional<Subscription> subscription = userId != null && !userId.isBlank()
                ? subscriptionRepo.findByUserId(userId)
                : subscriptionRepo.findByExternalSubscriptionId(subscriptionId);

        Subscription target = subscription.orElse(null);
        if (target == null) {
            return;
        }
        target.setPaymentProvider("stripe");
        target.setExternalSubscriptionId(subscriptionId);
        target.setPlan(mapPlan(eventType, object.path("status").asText("")));
        target.setStatus(mapStatus(object.path("status").asText("")));

        long currentPeriodStart = object.path("current_period_start").asLong(0L);
        long currentPeriodEnd = object.path("current_period_end").asLong(0L);
        if (currentPeriodStart > 0) {
            target.setCurrentPeriodStart(toDate(currentPeriodStart));
            target.setBillingAnchorDay(Math.min(target.getCurrentPeriodStart().getDayOfMonth(), 28));
        }
        if (currentPeriodEnd > 0) {
            target.setCurrentPeriodEnd(toDate(currentPeriodEnd));
        }

        subscriptionRepo.save(target);
    }

    private void verifySignature(String payload, String signatureHeader) {
        String timestamp = null;
        String expectedSignature = null;
        for (String part : signatureHeader.split(",")) {
            String trimmed = part.trim();
            if (trimmed.startsWith("t=")) {
                timestamp = trimmed.substring(2);
            } else if (trimmed.startsWith("v1=")) {
                expectedSignature = trimmed.substring(3);
            }
        }
        if (timestamp == null || expectedSignature == null) {
            throw new IllegalArgumentException("Invalid Stripe signature header");
        }
        verifyTimestamp(timestamp);

        String signedPayload = timestamp + "." + payload;
        String actualSignature = computeHmacSha256(signedPayload, properties.webhookSecret());
        if (!actualSignature.equals(expectedSignature)) {
            throw new IllegalArgumentException("Invalid Stripe webhook signature");
        }
    }

    private void verifyTimestamp(String timestamp) {
        long timestampSeconds;
        try {
            timestampSeconds = Long.parseLong(timestamp);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Invalid Stripe signature timestamp", e);
        }

        long ageSeconds = Math.abs(Instant.now().getEpochSecond() - timestampSeconds);
        if (ageSeconds > SIGNATURE_TOLERANCE_SECONDS) {
            throw new IllegalArgumentException("Expired Stripe webhook signature");
        }
    }

    private JsonNode readJson(String payload) {
        try {
            return objectMapper.readTree(payload);
        } catch (Exception e) {
            throw new IllegalArgumentException("Invalid Stripe webhook payload", e);
        }
    }

    private SubscriptionStatus mapStatus(String stripeStatus) {
        return switch (stripeStatus) {
            case "active", "trialing" -> SubscriptionStatus.ACTIVE;
            case "past_due", "unpaid" -> SubscriptionStatus.PAST_DUE;
            default -> SubscriptionStatus.CANCELED;
        };
    }

    private Plan mapPlan(String eventType, String stripeStatus) {
        if ("customer.subscription.deleted".equals(eventType)) {
            return Plan.FREE;
        }
        return switch (stripeStatus) {
            case "active", "trialing", "past_due", "unpaid" -> Plan.PRO;
            default -> Plan.FREE;
        };
    }

    private LocalDate toDate(long epochSeconds) {
        return Instant.ofEpochSecond(epochSeconds).atZone(ZoneOffset.UTC).toLocalDate();
    }

    private String computeHmacSha256(String payload, String secret) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] bytes = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            StringBuilder builder = new StringBuilder(bytes.length * 2);
            for (byte value : bytes) {
                builder.append(String.format("%02x", value));
            }
            return builder.toString();
        } catch (Exception e) {
            throw new IllegalStateException("Failed to validate Stripe webhook signature", e);
        }
    }
}

package io.errly.backend.application.usecase.billing;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.errly.backend.domain.Plan;
import io.errly.backend.domain.Subscription;
import io.errly.backend.domain.SubscriptionStatus;
import io.errly.backend.domain.port.SubscriptionRepositoryPort;
import io.errly.backend.infrastructure.stripe.StripeProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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

    private static final Logger log = LoggerFactory.getLogger(HandleStripeWebhookUseCase.class);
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
        log.info("event=billing.webhook.received provider=stripe signatureHeaderPresent={} payloadPresent={}",
                input.signatureHeader() != null && !input.signatureHeader().isBlank(),
                input.payload() != null && !input.payload().isBlank());
        verifySignature(input.payload(), input.signatureHeader());

        JsonNode root = readJson(input.payload());
        String eventType = root.path("type").asText("");
        JsonNode object = root.path("data").path("object");

        if (!eventType.startsWith("customer.subscription.")) {
            log.info("event=billing.webhook.ignored provider=stripe eventType={} reason=unsupported_event_type", eventType);
            return;
        }

        String subscriptionId = object.path("id").asText("");
        String userId = object.path("metadata").path("userId").asText(null);

        Optional<Subscription> subscription = userId != null && !userId.isBlank()
                ? subscriptionRepo.findByUserId(userId)
                : subscriptionRepo.findByExternalSubscriptionId(subscriptionId);

        Subscription target = subscription.orElse(null);
        if (target == null) {
            log.info("event=billing.webhook.ignored provider=stripe eventType={} subscriptionId={} reason=subscription_not_found",
                    eventType, subscriptionId);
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
        boolean cancelAtPeriodEnd = object.path("cancel_at_period_end").asBoolean(false);
        target.setCancelAtPeriodEnd(cancelAtPeriodEnd);
        target.setScheduledCancelAt(cancelAtPeriodEnd && currentPeriodEnd > 0 ? toDate(currentPeriodEnd) : null);

        if ("customer.subscription.deleted".equals(eventType)) {
            target.setCancelAtPeriodEnd(false);
            target.setScheduledCancelAt(null);
        }

        subscriptionRepo.save(target);
        log.info("event=billing.webhook.processed provider=stripe eventType={} userId={} subscriptionId={} plan={} status={}",
                eventType, target.getUserId(), subscriptionId, target.getPlan(), target.getStatus());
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
            log.warn("event=billing.webhook.rejected provider=stripe reason=invalid_signature_header");
            throw new IllegalArgumentException("Invalid Stripe signature header");
        }
        verifyTimestamp(timestamp);

        String signedPayload = timestamp + "." + payload;
        String actualSignature = computeHmacSha256(signedPayload, properties.webhookSecret());
        if (!actualSignature.equals(expectedSignature)) {
            log.warn("event=billing.webhook.rejected provider=stripe reason=signature_mismatch");
            throw new IllegalArgumentException("Invalid Stripe webhook signature");
        }
    }

    private void verifyTimestamp(String timestamp) {
        long timestampSeconds;
        try {
            timestampSeconds = Long.parseLong(timestamp);
        } catch (NumberFormatException e) {
            log.warn("event=billing.webhook.rejected provider=stripe reason=invalid_signature_timestamp");
            throw new IllegalArgumentException("Invalid Stripe signature timestamp", e);
        }

        long ageSeconds = Math.abs(Instant.now().getEpochSecond() - timestampSeconds);
        if (ageSeconds > SIGNATURE_TOLERANCE_SECONDS) {
            log.warn("event=billing.webhook.rejected provider=stripe reason=expired_signature ageSeconds={}", ageSeconds);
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

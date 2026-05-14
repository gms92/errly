package io.errly.backend.infrastructure.stripe;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestTemplate;

@Component
public class StripeApiClient {

    public record CreateCheckoutSessionInput(
            String priceId,
            String successUrl,
            String cancelUrl,
            String userId,
            String customerEmail
    ) {}

    public record CheckoutSession(String id, String url) {}

    public record CreateCustomerPortalSessionInput(String customerId, String returnUrl) {}

    public record CustomerPortalSession(String url) {}

    public record SubscriptionDetails(
            String id,
            String customerId,
            String status,
            long currentPeriodStart,
            long currentPeriodEnd,
            String userId
    ) {}

    private final RestTemplate restTemplate;
    private final StripeProperties properties;
    private final ObjectMapper objectMapper;

    public StripeApiClient(RestTemplate restTemplate, StripeProperties properties, ObjectMapper objectMapper) {
        this.restTemplate = restTemplate;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    public CheckoutSession createCheckoutSession(CreateCheckoutSessionInput input) {
        MultiValueMap<String, String> body = new LinkedMultiValueMap<>();
        body.add("mode", "subscription");
        body.add("success_url", input.successUrl());
        body.add("cancel_url", input.cancelUrl());
        body.add("line_items[0][price]", input.priceId());
        body.add("line_items[0][quantity]", "1");
        body.add("client_reference_id", input.userId());
        body.add("customer_email", input.customerEmail());
        body.add("subscription_data[metadata][userId]", input.userId());

        JsonNode payload = postForm("/v1/checkout/sessions", body);
        return new CheckoutSession(requiredText(payload, "id"), requiredText(payload, "url"));
    }

    public CustomerPortalSession createCustomerPortalSession(CreateCustomerPortalSessionInput input) {
        MultiValueMap<String, String> body = new LinkedMultiValueMap<>();
        body.add("customer", input.customerId());
        body.add("return_url", input.returnUrl());

        JsonNode payload = postForm("/v1/billing_portal/sessions", body);
        return new CustomerPortalSession(requiredText(payload, "url"));
    }

    public SubscriptionDetails retrieveSubscription(String subscriptionId) {
        JsonNode payload = get("/v1/subscriptions/" + subscriptionId);
        JsonNode metadata = payload.path("metadata");
        return new SubscriptionDetails(
                requiredText(payload, "id"),
                requiredText(payload, "customer"),
                requiredText(payload, "status"),
                payload.path("current_period_start").asLong(),
                payload.path("current_period_end").asLong(),
                metadata.path("userId").asText(null)
        );
    }

    private JsonNode postForm(String path, MultiValueMap<String, String> body) {
        HttpHeaders headers = authHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);
        ResponseEntity<String> response = restTemplate.postForEntity(
                properties.baseUrl() + path,
                new HttpEntity<>(body, headers),
                String.class
        );
        return parse(response.getBody());
    }

    private JsonNode get(String path) {
        HttpHeaders headers = authHeaders();
        ResponseEntity<String> response = restTemplate.exchange(
                properties.baseUrl() + path,
                org.springframework.http.HttpMethod.GET,
                new HttpEntity<>(headers),
                String.class
        );
        return parse(response.getBody());
    }

    private HttpHeaders authHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(properties.secretKey());
        return headers;
    }

    private JsonNode parse(String body) {
        try {
            JsonNode root = objectMapper.readTree(body);
            if (root.has("error")) {
                throw new IllegalStateException("Stripe API call failed: " + root.path("error").path("message").asText("unknown"));
            }
            return root;
        } catch (Exception e) {
            throw new IllegalStateException("Failed to parse Stripe API response", e);
        }
    }

    private String requiredText(JsonNode node, String field) {
        String value = node.path(field).asText(null);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Stripe API response missing field: " + field);
        }
        return value;
    }
}

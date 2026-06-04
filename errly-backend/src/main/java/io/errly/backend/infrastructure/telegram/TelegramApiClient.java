package io.errly.backend.infrastructure.telegram;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.List;
import java.util.Map;

@Component
public class TelegramApiClient {

    private static final Logger log = LoggerFactory.getLogger(TelegramApiClient.class);

    public record Destination(String id, String title, String type) {}

    private final RestTemplate restTemplate;
    private final TelegramProperties properties;

    public TelegramApiClient(RestTemplate restTemplate, TelegramProperties properties) {
        this.restTemplate = restTemplate;
        this.properties = properties;
    }

    public List<Destination> listDestinations(String telegramUserId) {
        if (!properties.enabled()) {
            log.info("Telegram destination listing skipped because integration is disabled telegramUserId={}", telegramUserId);
            return List.of();
        }
        if (properties.baseUrl() == null || properties.baseUrl().isBlank()) {
            log.info("Telegram destination listing skipped because baseUrl is not configured telegramUserId={}", telegramUserId);
            return List.of();
        }
        log.info("Telegram destination listing started telegramUserId={}", telegramUserId);
        ResponseEntity<List<Map<String, Object>>> response = restTemplate.exchange(
                properties.baseUrl() + "/users/" + telegramUserId + "/destinations",
                org.springframework.http.HttpMethod.GET,
                new HttpEntity<>(authHeaders()),
                new ParameterizedTypeReference<List<Map<String, Object>>>() {}
        );
        List<Map<String, Object>> payload = response.getBody();
        if (payload == null) {
            log.info("Telegram destination listing returned empty payload telegramUserId={}", telegramUserId);
            return List.of();
        }
        List<Destination> destinations = payload.stream()
                .map(destination -> new Destination(
                        stringValue(destination.get("id")),
                        stringValue(destination.get("title")),
                        stringValue(destination.get("type"))
                ))
                .toList();
        log.info("Telegram destination listing completed telegramUserId={} destinationCount={}",
                telegramUserId, destinations.size());
        return destinations;
    }

    private HttpHeaders authHeaders() {
        HttpHeaders headers = new HttpHeaders();
        if (properties.botToken() != null && !properties.botToken().isBlank()) {
            headers.setBearerAuth(properties.botToken());
        }
        return headers;
    }

    private String stringValue(Object value) {
        return value == null ? null : String.valueOf(value);
    }
}

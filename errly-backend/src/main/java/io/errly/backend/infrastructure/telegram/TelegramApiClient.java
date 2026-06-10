package io.errly.backend.infrastructure.telegram;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

@Component
public class TelegramApiClient {

    private static final Logger log = LoggerFactory.getLogger(TelegramApiClient.class);
    private static final String DEFAULT_BASE_URL = "https://api.telegram.org";

    public record Destination(String id, String title, String type) {}
    public record ConnectionCandidate(String telegramUserId, String telegramUsername, String privateChatId) {}

    private final RestTemplate restTemplate;
    private final TelegramProperties properties;

    public TelegramApiClient(RestTemplate restTemplate, TelegramProperties properties) {
        this.restTemplate = restTemplate;
        this.properties = properties;
    }

    public List<Destination> listDestinations(String telegramUserId) {
        if (!properties.enabled()) {
            log.warn("event=integration.api.skipped provider=telegram action=list_destinations telegramUserId={} reason=integration_disabled",
                    telegramUserId);
            return List.of();
        }
        if (properties.botToken() == null || properties.botToken().isBlank()) {
            log.warn("event=integration.api.skipped provider=telegram action=list_destinations telegramUserId={} reason=bot_token_missing",
                    telegramUserId);
            return List.of();
        }
        log.info("event=integration.api.started provider=telegram action=list_destinations telegramUserId={}", telegramUserId);
        Map<String, Destination> destinations = new LinkedHashMap<>();
        loadUpdates().stream()
                .map(update -> extractDestination(update, telegramUserId))
                .filter(Objects::nonNull)
                .forEach(destination -> destinations.putIfAbsent(destination.id(), destination));
        log.info("event=integration.api.completed provider=telegram action=list_destinations telegramUserId={} destinationCount={}",
                telegramUserId, destinations.size());
        return List.copyOf(destinations.values());
    }

    public Optional<ConnectionCandidate> findConnectionCandidate(String connectToken) {
        if (!properties.enabled()) {
            log.warn("event=integration.api.skipped provider=telegram action=find_connection_candidate reason=integration_disabled");
            return Optional.empty();
        }
        if (properties.botToken() == null || properties.botToken().isBlank()) {
            log.warn("event=integration.api.skipped provider=telegram action=find_connection_candidate reason=bot_token_missing");
            return Optional.empty();
        }
        log.info("event=integration.api.started provider=telegram action=find_connection_candidate");
        return loadUpdates().stream()
                .map(update -> extractConnectionCandidate(update, connectToken))
                .filter(Objects::nonNull)
                .findFirst();
    }

    public void sendMessage(String chatId, String text) {
        restTemplate.postForEntity(
                apiBaseUrl() + "/bot" + properties.botToken() + "/sendMessage",
                new HttpEntity<>(Map.of(
                        "chat_id", chatId,
                        "text", text,
                        "parse_mode", "Markdown"
                ), jsonHeaders()),
                Void.class
        );
    }

    private List<Map<String, Object>> loadUpdates() {
        ResponseEntity<Map<String, Object>> response = restTemplate.exchange(
                apiBaseUrl() + "/bot" + properties.botToken() + "/getUpdates",
                HttpMethod.GET,
                new HttpEntity<>(jsonHeaders()),
                new ParameterizedTypeReference<Map<String, Object>>() {}
        );
        Map<String, Object> payload = response.getBody();
        if (payload == null) {
            return List.of();
        }
        Object result = payload.get("result");
        if (!(result instanceof List<?> updates)) {
            return List.of();
        }
        return updates.stream()
                .filter(Map.class::isInstance)
                .map(value -> (Map<String, Object>) value)
                .toList();
    }

    private Destination extractDestination(Map<String, Object> update, String telegramUserId) {
        Map<String, Object> message = firstPresent(update, "message", "edited_message", "channel_post", "edited_channel_post");
        if (message != null) {
            Map<String, Object> chat = mapValue(message.get("chat"));
            if (chat != null && isRelevantChatForUser(chat, idFromMap(mapValue(message.get("from"))), telegramUserId)) {
                return toDestination(chat);
            }
        }

        Map<String, Object> myChatMember = mapValue(update.get("my_chat_member"));
        if (myChatMember != null) {
            Map<String, Object> chat = mapValue(myChatMember.get("chat"));
            String actorId = idFromMap(mapValue(myChatMember.get("from")));
            if (chat != null && telegramUserId.equals(actorId)) {
                return toDestination(chat);
            }
        }

        return null;
    }

    private ConnectionCandidate extractConnectionCandidate(Map<String, Object> update, String connectToken) {
        Map<String, Object> message = firstPresent(update, "message", "edited_message");
        if (message == null) {
            return null;
        }

        String text = stringValue(message.get("text"));
        String botUsername = properties.botUsername();
        boolean matchesStart = text != null && (
                text.equals("/start " + connectToken)
                        || (botUsername != null && !botUsername.isBlank()
                        && text.equals("/start@" + botUsername + " " + connectToken))
        );
        if (!matchesStart) {
            return null;
        }

        Map<String, Object> from = mapValue(message.get("from"));
        Map<String, Object> chat = mapValue(message.get("chat"));
        if (from == null || chat == null) {
            return null;
        }

        String telegramUserId = idFromMap(from);
        if (telegramUserId == null) {
            return null;
        }

        return new ConnectionCandidate(
                telegramUserId,
                preferredUsername(from, chat),
                stringValue(chat.get("id"))
        );
    }

    private boolean isRelevantChatForUser(Map<String, Object> chat, String actorId, String telegramUserId) {
        String chatType = stringValue(chat.get("type"));
        String chatId = stringValue(chat.get("id"));
        if (chatType == null || chatId == null) {
            return false;
        }
        if ("private".equalsIgnoreCase(chatType)) {
            return telegramUserId.equals(chatId) || telegramUserId.equals(actorId);
        }
        return telegramUserId.equals(actorId);
    }

    private Destination toDestination(Map<String, Object> chat) {
        String type = stringValue(chat.get("type"));
        String id = stringValue(chat.get("id"));
        String title = "private".equalsIgnoreCase(type) ? preferredPrivateTitle(chat) : stringValue(chat.get("title"));
        return new Destination(id, title != null ? title : id, type);
    }

    private String preferredPrivateTitle(Map<String, Object> chat) {
        String username = stringValue(chat.get("username"));
        if (username != null && !username.isBlank()) {
            return username;
        }
        String firstName = stringValue(chat.get("first_name"));
        String lastName = stringValue(chat.get("last_name"));
        String fullName = ((firstName != null ? firstName : "") + " " + (lastName != null ? lastName : "")).trim();
        return fullName.isBlank() ? stringValue(chat.get("id")) : fullName;
    }

    private String preferredUsername(Map<String, Object> from, Map<String, Object> chat) {
        String username = stringValue(from.get("username"));
        if (username != null && !username.isBlank()) {
            return username;
        }
        return preferredPrivateTitle(chat);
    }

    private Map<String, Object> firstPresent(Map<String, Object> source, String... keys) {
        for (String key : keys) {
            Map<String, Object> value = mapValue(source.get(key));
            if (value != null) {
                return value;
            }
        }
        return null;
    }

    private Map<String, Object> mapValue(Object value) {
        if (value instanceof Map<?, ?> map) {
            return (Map<String, Object>) map;
        }
        return null;
    }

    private String idFromMap(Map<String, Object> source) {
        return source == null ? null : stringValue(source.get("id"));
    }

    private HttpHeaders jsonHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        return headers;
    }

    private String apiBaseUrl() {
        String configured = properties.baseUrl();
        return configured == null || configured.isBlank() ? DEFAULT_BASE_URL : configured;
    }

    private String stringValue(Object value) {
        return value == null ? null : String.valueOf(value);
    }
}

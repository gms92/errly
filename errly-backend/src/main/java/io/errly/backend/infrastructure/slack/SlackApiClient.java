package io.errly.backend.infrastructure.slack;

import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Component
public class SlackApiClient {

    public record OAuthExchange(String botAccessToken, String teamId, String teamName, String botUserId) {}
    public record Channel(String id, String name) {}

    private final RestTemplate restTemplate;
    private final SlackProperties properties;

    public SlackApiClient(RestTemplate restTemplate, SlackProperties properties) {
        this.restTemplate = restTemplate;
        this.properties = properties;
    }

    public OAuthExchange exchangeOAuthCode(String code) {
        MultiValueMap<String, String> body = new LinkedMultiValueMap<>();
        body.add("client_id", properties.clientId());
        body.add("client_secret", properties.clientSecret());
        body.add("code", code);
        body.add("redirect_uri", properties.redirectUri());

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);

        ResponseEntity<Map<String, Object>> response = restTemplate.exchange(
                properties.baseUrl() + "/oauth.v2.access",
                org.springframework.http.HttpMethod.POST,
                new HttpEntity<>(body, headers),
                new ParameterizedTypeReference<Map<String, Object>>() {}
        );

        Map<String, Object> payload = response.getBody();
        requireOk(payload, "oauth.v2.access");

        Map<String, Object> team = castMap(payload.get("team"));
        Map<String, Object> botUser = castMap(payload.get("bot_user_id"));
        String botUserId = botUser == null ? stringValue(payload.get("bot_user_id")) : stringValue(botUser.get("id"));

        return new OAuthExchange(
                stringValue(payload.get("access_token")),
                stringValue(team.get("id")),
                stringValue(team.get("name")),
                botUserId
        );
    }

    public List<Channel> listChannels(String botAccessToken) {
        HttpHeaders headers = authHeaders(botAccessToken);
        HttpEntity<Void> request = new HttpEntity<>(headers);
        List<Channel> channels = new ArrayList<>();
        String cursor = null;

        do {
            String url = UriComponentsBuilder.fromUriString(properties.baseUrl() + "/conversations.list")
                    .queryParam("exclude_archived", true)
                    .queryParam("limit", 1000)
                    .queryParam("types", "public_channel,private_channel")
                    .queryParamIfPresent("cursor", java.util.Optional.ofNullable(cursor).filter(value -> !value.isBlank()))
                    .build()
                    .toUriString();

            ResponseEntity<Map<String, Object>> response = restTemplate.exchange(
                    url,
                    org.springframework.http.HttpMethod.GET,
                    request,
                    new ParameterizedTypeReference<Map<String, Object>>() {}
            );

            Map<String, Object> payload = response.getBody();
            requireOk(payload, "conversations.list");

            Object rawChannels = payload.get("channels");
            if (rawChannels instanceof List<?> pageChannels) {
                channels.addAll(pageChannels.stream()
                        .filter(Map.class::isInstance)
                        .map(Map.class::cast)
                        .map(channel -> new Channel(stringValue(channel.get("id")), stringValue(channel.get("name"))))
                        .toList());
            }

            cursor = extractNextCursor(payload);
        } while (cursor != null);

        return channels;
    }

    public void postMessage(String botAccessToken, String channelId, String text) {
        HttpHeaders headers = authHeaders(botAccessToken);
        headers.setContentType(MediaType.APPLICATION_JSON);

        ResponseEntity<Map<String, Object>> response = restTemplate.exchange(
                properties.baseUrl() + "/chat.postMessage",
                org.springframework.http.HttpMethod.POST,
                new HttpEntity<>(Map.of("channel", channelId, "text", text), headers),
                new ParameterizedTypeReference<Map<String, Object>>() {}
        );

        requireOk(response.getBody(), "chat.postMessage");
    }

    private HttpHeaders authHeaders(String botAccessToken) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(botAccessToken);
        return headers;
    }

    private void requireOk(Map<String, Object> payload, String operation) {
        if (payload == null || !Boolean.TRUE.equals(payload.get("ok"))) {
            throw new IllegalStateException("Slack API call failed: " + operation);
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> castMap(Object value) {
        return value instanceof Map<?, ?> map ? (Map<String, Object>) map : null;
    }

    private String stringValue(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private String extractNextCursor(Map<String, Object> payload) {
        Map<String, Object> metadata = castMap(payload.get("response_metadata"));
        String cursor = metadata == null ? null : stringValue(metadata.get("next_cursor"));
        return cursor == null || cursor.isBlank() ? null : cursor;
    }
}

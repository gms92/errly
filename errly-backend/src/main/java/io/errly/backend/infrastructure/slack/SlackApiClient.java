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

        ResponseEntity<Map<String, Object>> response = restTemplate.exchange(
                properties.baseUrl() + "/conversations.list?exclude_archived=true&limit=1000",
                org.springframework.http.HttpMethod.GET,
                request,
                new ParameterizedTypeReference<Map<String, Object>>() {}
        );

        Map<String, Object> payload = response.getBody();
        requireOk(payload, "conversations.list");

        Object rawChannels = payload.get("channels");
        if (!(rawChannels instanceof List<?> channels)) {
            return List.of();
        }

        return channels.stream()
                .filter(Map.class::isInstance)
                .map(Map.class::cast)
                .map(channel -> new Channel(stringValue(channel.get("id")), stringValue(channel.get("name"))))
                .toList();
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
}

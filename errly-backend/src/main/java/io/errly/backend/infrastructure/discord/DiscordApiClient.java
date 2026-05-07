package io.errly.backend.infrastructure.discord;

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
public class DiscordApiClient {

    public record TokenResponse(String accessToken, String refreshToken, String tokenType, String scope) {}
    public record DiscordUser(String id, String username) {}
    public record Guild(String id, String name) {}
    public record Channel(String id, String name, int type) {}

    private final RestTemplate restTemplate;
    private final DiscordProperties properties;

    public DiscordApiClient(RestTemplate restTemplate, DiscordProperties properties) {
        this.restTemplate = restTemplate;
        this.properties = properties;
    }

    public TokenResponse exchangeOAuthCode(String code) {
        MultiValueMap<String, String> body = new LinkedMultiValueMap<>();
        body.add("client_id", properties.clientId());
        body.add("client_secret", properties.clientSecret());
        body.add("grant_type", "authorization_code");
        body.add("code", code);
        body.add("redirect_uri", properties.redirectUri());

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);

        ResponseEntity<Map<String, Object>> response = restTemplate.exchange(
                properties.baseUrl() + "/oauth2/token",
                org.springframework.http.HttpMethod.POST,
                new HttpEntity<>(body, headers),
                new ParameterizedTypeReference<Map<String, Object>>() {}
        );

        Map<String, Object> payload = requireBody(response.getBody(), "oauth2/token");
        return new TokenResponse(
                stringValue(payload.get("access_token")),
                stringValue(payload.get("refresh_token")),
                stringValue(payload.get("token_type")),
                stringValue(payload.get("scope"))
        );
    }

    public DiscordUser fetchCurrentUser(String accessToken) {
        ResponseEntity<Map<String, Object>> response = restTemplate.exchange(
                properties.baseUrl() + "/users/@me",
                org.springframework.http.HttpMethod.GET,
                new HttpEntity<>(authHeaders(accessToken)),
                new ParameterizedTypeReference<Map<String, Object>>() {}
        );
        Map<String, Object> payload = requireBody(response.getBody(), "users/@me");
        return new DiscordUser(stringValue(payload.get("id")), stringValue(payload.get("username")));
    }

    public List<Guild> listGuilds(String accessToken) {
        ResponseEntity<List<Map<String, Object>>> response = restTemplate.exchange(
                properties.baseUrl() + "/users/@me/guilds",
                org.springframework.http.HttpMethod.GET,
                new HttpEntity<>(authHeaders(accessToken)),
                new ParameterizedTypeReference<List<Map<String, Object>>>() {}
        );
        List<Map<String, Object>> payload = response.getBody();
        if (payload == null) {
            return List.of();
        }
        return payload.stream()
                .map(guild -> new Guild(stringValue(guild.get("id")), stringValue(guild.get("name"))))
                .toList();
    }

    public List<Channel> listGuildChannels(String accessToken, String guildId) {
        ResponseEntity<List<Map<String, Object>>> response = restTemplate.exchange(
                properties.baseUrl() + "/guilds/" + guildId + "/channels",
                org.springframework.http.HttpMethod.GET,
                new HttpEntity<>(authHeaders(preferredBotOrUserToken(accessToken))),
                new ParameterizedTypeReference<List<Map<String, Object>>>() {}
        );
        List<Map<String, Object>> payload = response.getBody();
        if (payload == null) {
            return List.of();
        }
        return payload.stream()
                .map(channel -> new Channel(
                        stringValue(channel.get("id")),
                        stringValue(channel.get("name")),
                        intValue(channel.get("type"))
                ))
                .toList();
    }

    public void postMessage(String accessToken, String channelId, String text) {
        HttpHeaders headers = authHeaders(preferredBotOrUserToken(accessToken));
        headers.setContentType(MediaType.APPLICATION_JSON);

        restTemplate.exchange(
                properties.baseUrl() + "/channels/" + channelId + "/messages",
                org.springframework.http.HttpMethod.POST,
                new HttpEntity<>(Map.of("content", text), headers),
                new ParameterizedTypeReference<Map<String, Object>>() {}
        );
    }

    private HttpHeaders authHeaders(String accessToken) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(accessToken);
        return headers;
    }

    private String preferredBotOrUserToken(String accessToken) {
        if (properties.botToken() != null && !properties.botToken().isBlank()) {
            return properties.botToken();
        }
        return accessToken;
    }

    private Map<String, Object> requireBody(Map<String, Object> payload, String operation) {
        if (payload == null) {
            throw new IllegalStateException("Discord API call failed: " + operation);
        }
        return payload;
    }

    private int intValue(Object value) {
        if (value instanceof Number number) {
            return number.intValue();
        }
        if (value == null) {
            return -1;
        }
        return Integer.parseInt(String.valueOf(value));
    }

    private String stringValue(Object value) {
        return value == null ? null : String.valueOf(value);
    }
}

package io.errly.backend.infrastructure.discord;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

import java.util.List;
import java.util.Map;

@Component
public class DiscordApiClient {

    private static final Logger log = LoggerFactory.getLogger(DiscordApiClient.class);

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
        log.info("event=integration.api.started provider=discord action=oauth_exchange redirectUri={} codePresent={}",
                properties.redirectUri(), !code.isBlank());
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
        TokenResponse token = new TokenResponse(
                stringValue(payload.get("access_token")),
                stringValue(payload.get("refresh_token")),
                stringValue(payload.get("token_type")),
                stringValue(payload.get("scope"))
        );
        log.info("event=integration.api.completed provider=discord action=oauth_exchange tokenType={} scopes={}",
                token.tokenType(), token.scope());
        return token;
    }

    public DiscordUser fetchCurrentUser(String accessToken) {
        log.info("event=integration.api.started provider=discord action=fetch_current_user");
        ResponseEntity<Map<String, Object>> response = restTemplate.exchange(
                properties.baseUrl() + "/users/@me",
                org.springframework.http.HttpMethod.GET,
                new HttpEntity<>(authHeaders(accessToken)),
                new ParameterizedTypeReference<Map<String, Object>>() {}
        );
        Map<String, Object> payload = requireBody(response.getBody(), "users/@me");
        DiscordUser user = new DiscordUser(stringValue(payload.get("id")), stringValue(payload.get("username")));
        log.info("event=integration.api.completed provider=discord action=fetch_current_user discordUserId={} username={}",
                user.id(), user.username());
        return user;
    }

    public List<Guild> listGuilds(String accessToken) {
        log.info("event=integration.api.started provider=discord action=list_guilds");
        ResponseEntity<List<Map<String, Object>>> response = restTemplate.exchange(
                properties.baseUrl() + "/users/@me/guilds",
                org.springframework.http.HttpMethod.GET,
                new HttpEntity<>(authHeaders(accessToken)),
                new ParameterizedTypeReference<List<Map<String, Object>>>() {}
        );
        List<Map<String, Object>> payload = response.getBody();
        if (payload == null) {
            log.info("event=integration.api.completed provider=discord action=list_guilds guildCount=0 reason=empty_payload");
            return List.of();
        }
        List<Guild> guilds = payload.stream()
                .map(guild -> new Guild(stringValue(guild.get("id")), stringValue(guild.get("name"))))
                .toList();
        log.info("event=integration.api.completed provider=discord action=list_guilds guildCount={}", guilds.size());
        return guilds;
    }

    public List<Channel> listGuildChannels(String accessToken, String guildId) {
        boolean usingBotToken = properties.botToken() != null && !properties.botToken().isBlank();
        log.info("event=integration.api.started provider=discord action=list_channels guildId={} usingBotToken={}",
                guildId, usingBotToken);
        ResponseEntity<List<Map<String, Object>>> response;
        try {
            response = restTemplate.exchange(
                    properties.baseUrl() + "/guilds/" + guildId + "/channels",
                    org.springframework.http.HttpMethod.GET,
                    new HttpEntity<>(authHeaders(preferredBotOrUserToken(accessToken), usingBotToken)),
                    new ParameterizedTypeReference<List<Map<String, Object>>>() {}
            );
        } catch (HttpClientErrorException.Forbidden e) {
            if (e.getResponseBodyAsString().contains("\"code\": 50001")) {
                log.warn("event=integration.api.failed provider=discord action=list_channels guildId={} usingBotToken={} reason=missing_bot_access",
                        guildId, usingBotToken);
                throw new IllegalStateException("Discord bot does not have access to this server yet. Add the Errly bot to the selected server and try again.");
            }
            throw e;
        }
        List<Map<String, Object>> payload = response.getBody();
        if (payload == null) {
            log.info("event=integration.api.completed provider=discord action=list_channels guildId={} channelCount=0 reason=empty_payload",
                    guildId);
            return List.of();
        }
        List<Channel> channels = payload.stream()
                .map(channel -> new Channel(
                        stringValue(channel.get("id")),
                        stringValue(channel.get("name")),
                        intValue(channel.get("type"))
                ))
                .toList();
        log.info("event=integration.api.completed provider=discord action=list_channels guildId={} channelCount={}",
                guildId, channels.size());
        return channels;
    }

    public void postMessage(String accessToken, String channelId, String text) {
        boolean usingBotToken = properties.botToken() != null && !properties.botToken().isBlank();
        log.info("event=integration.api.started provider=discord action=post_message channelId={} usingBotToken={} textLength={}",
                channelId, usingBotToken,
                text != null ? text.length() : 0);
        HttpHeaders headers = authHeaders(preferredBotOrUserToken(accessToken), usingBotToken);
        headers.setContentType(MediaType.APPLICATION_JSON);

        restTemplate.exchange(
                properties.baseUrl() + "/channels/" + channelId + "/messages",
                org.springframework.http.HttpMethod.POST,
                new HttpEntity<>(Map.of("content", text), headers),
                new ParameterizedTypeReference<Map<String, Object>>() {}
        );
        log.info("event=integration.api.completed provider=discord action=post_message channelId={}", channelId);
    }

    private HttpHeaders authHeaders(String accessToken) {
        return authHeaders(accessToken, false);
    }

    private HttpHeaders authHeaders(String accessToken, boolean botToken) {
        HttpHeaders headers = new HttpHeaders();
        headers.set(HttpHeaders.AUTHORIZATION, (botToken ? "Bot " : "Bearer ") + accessToken);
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

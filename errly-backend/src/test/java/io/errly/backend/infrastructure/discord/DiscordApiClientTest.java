package io.errly.backend.infrastructure.discord;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestTemplate;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DiscordApiClientTest {

    @Test
    void listsGuildChannelsUsingBotAuthorizationWhenBotTokenIsConfigured() {
        RestTemplate restTemplate = mock(RestTemplate.class);
        DiscordProperties properties = new DiscordProperties(
                true,
                "",
                "",
                "https://discord.test/callback",
                "identify guilds",
                "274877906944",
                "bot-token-123",
                "https://discord.test/api"
        );
        DiscordApiClient client = new DiscordApiClient(restTemplate, properties);

        when(restTemplate.exchange(
                eq("https://discord.test/api/guilds/G1/channels"),
                eq(org.springframework.http.HttpMethod.GET),
                any(),
                any(ParameterizedTypeReference.class)
        )).thenReturn(ResponseEntity.ok(List.of(
                Map.of("id", "D1", "name", "prod-errors", "type", 0)
        )));

        client.listGuildChannels("user-access-token", "G1");

        ArgumentCaptor<HttpEntity> requestCaptor = ArgumentCaptor.forClass(HttpEntity.class);
        verify(restTemplate).exchange(
                eq("https://discord.test/api/guilds/G1/channels"),
                eq(org.springframework.http.HttpMethod.GET),
                requestCaptor.capture(),
                any(ParameterizedTypeReference.class)
        );

        HttpHeaders headers = requestCaptor.getValue().getHeaders();
        assertThat(headers.getFirst(HttpHeaders.AUTHORIZATION)).isEqualTo("Bot bot-token-123");
    }

    @Test
    void postsMessageUsingBotAuthorizationWhenBotTokenIsConfigured() {
        RestTemplate restTemplate = mock(RestTemplate.class);
        DiscordProperties properties = new DiscordProperties(
                true,
                "",
                "",
                "https://discord.test/callback",
                "identify guilds",
                "274877906944",
                "bot-token-123",
                "https://discord.test/api"
        );
        DiscordApiClient client = new DiscordApiClient(restTemplate, properties);

        when(restTemplate.exchange(
                eq("https://discord.test/api/channels/D1/messages"),
                eq(org.springframework.http.HttpMethod.POST),
                any(),
                any(ParameterizedTypeReference.class)
        )).thenReturn(ResponseEntity.ok(Map.of("id", "m1")));

        client.postMessage("user-access-token", "D1", "hello");

        ArgumentCaptor<HttpEntity> requestCaptor = ArgumentCaptor.forClass(HttpEntity.class);
        verify(restTemplate).exchange(
                eq("https://discord.test/api/channels/D1/messages"),
                eq(org.springframework.http.HttpMethod.POST),
                requestCaptor.capture(),
                any(ParameterizedTypeReference.class)
        );

        HttpHeaders headers = requestCaptor.getValue().getHeaders();
        assertThat(headers.getFirst(HttpHeaders.AUTHORIZATION)).isEqualTo("Bot bot-token-123");
    }
}

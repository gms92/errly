package io.errly.backend.infrastructure.telegram;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestTemplate;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class TelegramApiClientTest {

    RestTemplate restTemplate;
    TelegramApiClient client;

    @BeforeEach
    void setUp() {
        restTemplate = mock(RestTemplate.class);
        client = new TelegramApiClient(restTemplate, new TelegramProperties(true, "bot-token", "errly_bot", null));
    }

    @Test
    void listsDestinationsFromOfficialTelegramUpdates() {
        when(restTemplate.exchange(
                eq("https://api.telegram.org/botbot-token/getUpdates"),
                eq(HttpMethod.GET),
                any(HttpEntity.class),
                any(ParameterizedTypeReference.class)
        )).thenReturn(ResponseEntity.ok(Map.of(
                "ok", true,
                "result", List.of(
                        Map.of(
                                "message", Map.of(
                                        "from", Map.of("id", 1001),
                                        "chat", Map.of("id", 1001, "type", "private", "username", "errly_user")
                                )
                        ),
                        Map.of(
                                "message", Map.of(
                                        "from", Map.of("id", 1001),
                                        "chat", Map.of("id", -2001, "type", "group", "title", "Backend Alerts")
                                )
                        ),
                        Map.of(
                                "my_chat_member", Map.of(
                                        "from", Map.of("id", 1001),
                                        "chat", Map.of("id", -3001, "type", "channel", "title", "Prod Incidents")
                                )
                        )
                )
        )));

        List<TelegramApiClient.Destination> destinations = client.listDestinations("1001");

        assertThat(destinations).containsExactly(
                new TelegramApiClient.Destination("1001", "errly_user", "private"),
                new TelegramApiClient.Destination("-2001", "Backend Alerts", "group"),
                new TelegramApiClient.Destination("-3001", "Prod Incidents", "channel")
        );
    }

    @Test
    void resolvesConnectionCandidateFromStartMessage() {
        when(restTemplate.exchange(
                eq("https://api.telegram.org/botbot-token/getUpdates"),
                eq(HttpMethod.GET),
                any(HttpEntity.class),
                any(ParameterizedTypeReference.class)
        )).thenReturn(ResponseEntity.ok(Map.of(
                "ok", true,
                "result", List.of(
                        Map.of(
                                "message", Map.of(
                                        "text", "/start errly-connect-user-1",
                                        "from", Map.of("id", 1001, "username", "errly_user"),
                                        "chat", Map.of("id", 1001, "type", "private", "username", "errly_user")
                                )
                        )
                )
        )));

        TelegramApiClient.ConnectionCandidate candidate = client.findConnectionCandidate("errly-connect-user-1").orElseThrow();

        assertThat(candidate.telegramUserId()).isEqualTo("1001");
        assertThat(candidate.telegramUsername()).isEqualTo("errly_user");
        assertThat(candidate.privateChatId()).isEqualTo("1001");
    }

    @Test
    void skipsExternalCallsWhenDisabled() {
        TelegramApiClient disabledClient = new TelegramApiClient(
                restTemplate,
                new TelegramProperties(false, "bot-token", "errly_bot", null)
        );

        assertThat(disabledClient.listDestinations("1001")).isEmpty();
        assertThat(disabledClient.findConnectionCandidate("errly-connect-user-1")).isEmpty();

        verifyNoInteractions(restTemplate);
    }

    @Test
    void sendsMessagesThroughOfficialTelegramBotApi() {
        client.sendMessage("chat-1", "hello");

        verify(restTemplate).postForEntity(
                eq("https://api.telegram.org/botbot-token/sendMessage"),
                any(HttpEntity.class),
                eq(Void.class)
        );
    }
}

package io.errly.backend.infrastructure.slack;

import org.junit.jupiter.api.Test;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestTemplate;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SlackApiClientTest {

    @Test
    void listsPublicAndPrivateChannelsAcrossPages() {
        RestTemplate restTemplate = mock(RestTemplate.class);
        SlackProperties properties = new SlackProperties(
                false,
                "",
                "",
                "",
                "channels:read,groups:read,chat:write",
                "https://slack.test/api",
                false,
                "TLOCAL",
                "Local Workspace"
        );
        SlackApiClient client = new SlackApiClient(restTemplate, properties);

        when(restTemplate.exchange(eq("https://slack.test/api/conversations.list?exclude_archived=true&limit=1000&types=public_channel,private_channel"),
                eq(org.springframework.http.HttpMethod.GET),
                any(),
                any(ParameterizedTypeReference.class)))
                .thenReturn(ResponseEntity.ok(Map.of(
                        "ok", true,
                        "channels", List.of(
                                Map.of("id", "C1", "name", "backend-alerts"),
                                Map.of("id", "G1", "name", "private-incidents")
                        ),
                        "response_metadata", Map.of("next_cursor", "cursor-2")
                )));

        when(restTemplate.exchange(eq("https://slack.test/api/conversations.list?exclude_archived=true&limit=1000&types=public_channel,private_channel&cursor=cursor-2"),
                eq(org.springframework.http.HttpMethod.GET),
                any(),
                any(ParameterizedTypeReference.class)))
                .thenReturn(ResponseEntity.ok(Map.of(
                        "ok", true,
                        "channels", List.of(
                                Map.of("id", "C2", "name", "prod-errors")
                        ),
                        "response_metadata", Map.of("next_cursor", "")
                )));

        List<SlackApiClient.Channel> channels = client.listChannels("xoxb-token");

        assertThat(channels).containsExactly(
                new SlackApiClient.Channel("C1", "backend-alerts"),
                new SlackApiClient.Channel("G1", "private-incidents"),
                new SlackApiClient.Channel("C2", "prod-errors")
        );
    }
}

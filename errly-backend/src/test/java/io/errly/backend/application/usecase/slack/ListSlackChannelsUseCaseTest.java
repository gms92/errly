package io.errly.backend.application.usecase.slack;

import io.errly.backend.domain.SlackWorkspaceConnection;
import io.errly.backend.domain.User;
import io.errly.backend.domain.port.SlackWorkspaceConnectionRepositoryPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import io.errly.backend.infrastructure.slack.SlackApiClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ListSlackChannelsUseCaseTest {

    UserRepositoryPort userRepo;
    SlackWorkspaceConnectionRepositoryPort repo;
    SlackApiClient slackApiClient;
    ListSlackChannelsUseCase useCase;

    @BeforeEach
    void setUp() {
        userRepo = mock(UserRepositoryPort.class);
        repo = mock(SlackWorkspaceConnectionRepositoryPort.class);
        slackApiClient = mock(SlackApiClient.class);
        useCase = new ListSlackChannelsUseCase(userRepo, repo, slackApiClient);
    }

    @Test
    void listsChannelsFromConnectedWorkspace() {
        when(userRepo.findByEmail("user@example.com")).thenReturn(Optional.of(user("user-1")));
        when(repo.findByUserId("user-1")).thenReturn(Optional.of(connection("user-1", "xoxb-token")));
        when(slackApiClient.listChannels("xoxb-token")).thenReturn(List.of(
                new SlackApiClient.Channel("C1", "backend-alerts"),
                new SlackApiClient.Channel("C2", "prod-incidents")
        ));

        ListSlackChannelsUseCase.Output output = useCase.execute(new ListSlackChannelsUseCase.Input("user@example.com"));

        assertThat(output.channels()).extracting(ListSlackChannelsUseCase.Channel::id, ListSlackChannelsUseCase.Channel::name)
                .containsExactly(tuple("C1", "backend-alerts"), tuple("C2", "prod-incidents"));
    }

    private User user(String id) {
        User user = new User();
        user.setEmail(id + "@example.com");
        try {
            var field = User.class.getDeclaredField("id");
            field.setAccessible(true);
            field.set(user, id);
            return user;
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private SlackWorkspaceConnection connection(String userId, String botToken) {
        SlackWorkspaceConnection connection = new SlackWorkspaceConnection();
        connection.setUserId(userId);
        connection.setSlackTeamId("T1");
        connection.setSlackTeamName("Errly Workspace");
        connection.setBotAccessToken(botToken);
        connection.setBotUserId("B1");
        return connection;
    }
}

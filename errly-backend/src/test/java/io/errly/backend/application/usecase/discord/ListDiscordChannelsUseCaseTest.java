package io.errly.backend.application.usecase.discord;

import io.errly.backend.domain.DiscordConnection;
import io.errly.backend.domain.User;
import io.errly.backend.domain.port.DiscordConnectionRepositoryPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import io.errly.backend.infrastructure.discord.DiscordApiClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ListDiscordChannelsUseCaseTest {

    UserRepositoryPort userRepo;
    DiscordConnectionRepositoryPort repo;
    DiscordApiClient discordApiClient;
    ListDiscordChannelsUseCase useCase;

    @BeforeEach
    void setUp() {
        userRepo = mock(UserRepositoryPort.class);
        repo = mock(DiscordConnectionRepositoryPort.class);
        discordApiClient = mock(DiscordApiClient.class);
        useCase = new ListDiscordChannelsUseCase(userRepo, repo, discordApiClient);
    }

    @Test
    void listsTextChannelsForGuild() {
        when(userRepo.findByEmail("user@example.com")).thenReturn(Optional.of(user("user-1")));
        when(repo.findByUserId("user-1")).thenReturn(Optional.of(connection("user-1", "access-1")));
        when(discordApiClient.listGuildChannels("access-1", "G1")).thenReturn(List.of(
                new DiscordApiClient.Channel("D1", "prod-errors", 0),
                new DiscordApiClient.Channel("D2", "voice-room", 2)
        ));

        ListDiscordChannelsUseCase.Output output = useCase.execute(new ListDiscordChannelsUseCase.Input("user@example.com", "G1"));

        assertThat(output.channels())
                .extracting(ListDiscordChannelsUseCase.Channel::id, ListDiscordChannelsUseCase.Channel::name)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("D1", "prod-errors"));
    }

    private User user(String id) {
        User user = new User();
        user.setEmail("user@example.com");
        try {
            var field = User.class.getDeclaredField("id");
            field.setAccessible(true);
            field.set(user, id);
            return user;
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private DiscordConnection connection(String userId, String accessToken) {
        DiscordConnection connection = new DiscordConnection();
        connection.setUserId(userId);
        connection.setDiscordUserId("discord-user-1");
        connection.setAccessToken(accessToken);
        connection.setTokenType("Bearer");
        return connection;
    }
}

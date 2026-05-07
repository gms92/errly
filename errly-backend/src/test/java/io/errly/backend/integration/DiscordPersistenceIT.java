package io.errly.backend.integration;

import io.errly.backend.domain.DiscordConnection;
import io.errly.backend.domain.Project;
import io.errly.backend.domain.User;
import io.errly.backend.repository.DiscordConnectionRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

class DiscordPersistenceIT extends IntegrationTestBase {

    @Autowired
    DiscordConnectionRepository discordConnectionRepository;

    @Test
    void persistsDiscordProjectSettingsAndConnection() {
        User user = new User();
        user.setEmail("discord@example.com");
        user = userRepository.save(user);

        Project project = new Project();
        project.setName("Checkout API");
        project.setUser(user);
        project.setDiscordAlertsEnabled(true);
        project.setDiscordGuildId("G123");
        project.setDiscordGuildName("Errly Guild");
        project.setDiscordChannelId("D456");
        project.setDiscordChannelName("prod-errors");
        project = projectRepository.save(project);

        DiscordConnection connection = new DiscordConnection();
        connection.setUserId(user.getId());
        connection.setDiscordUserId("discord-user-1");
        connection.setUsername("errly-dev");
        connection.setAccessToken("access-1");
        connection.setRefreshToken("refresh-1");
        connection.setTokenType("Bearer");
        connection.setScope("identify guilds");
        discordConnectionRepository.save(connection);

        Project persistedProject = projectRepository.findById(project.getId()).orElseThrow();
        DiscordConnection persistedConnection = discordConnectionRepository.findByUserId(user.getId()).orElseThrow();

        assertThat(persistedProject.isDiscordAlertsEnabled()).isTrue();
        assertThat(persistedProject.getDiscordGuildId()).isEqualTo("G123");
        assertThat(persistedProject.getDiscordChannelId()).isEqualTo("D456");
        assertThat(persistedConnection.getDiscordUserId()).isEqualTo("discord-user-1");
        assertThat(persistedConnection.getUsername()).isEqualTo("errly-dev");
    }
}

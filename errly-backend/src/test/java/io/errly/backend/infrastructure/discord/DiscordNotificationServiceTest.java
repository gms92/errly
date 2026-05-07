package io.errly.backend.infrastructure.discord;

import io.errly.backend.domain.DiscordConnection;
import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.Project;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class DiscordNotificationServiceTest {

    DiscordApiClient discordApiClient;
    DiscordNotificationService service;

    @BeforeEach
    void setUp() {
        discordApiClient = mock(DiscordApiClient.class);
        service = new DiscordNotificationService(discordApiClient);
        service.baseUrl = "https://app.errly.io";
    }

    @Test
    void formatsNewErrorAlertForDiscordChannel() {
        DiscordConnection connection = connection();
        Project project = project();
        ErrorDocument error = error();

        service.sendNewErrorAlert(project, error, connection);

        verify(discordApiClient).postMessage(eq("discord-access-token"), eq("D1"), contains("Checkout API"));
    }

    private DiscordConnection connection() {
        DiscordConnection connection = new DiscordConnection();
        connection.setAccessToken("discord-access-token");
        return connection;
    }

    private Project project() {
        Project project = new Project();
        project.setName("Checkout API");
        project.setDiscordChannelId("D1");
        return project;
    }

    private ErrorDocument error() {
        ErrorDocument error = new ErrorDocument();
        error.setId("err-1");
        error.setExceptionClass("java.lang.IllegalStateException");
        error.setTopClass("com.example.CheckoutService");
        error.setTopMethod("charge");
        error.setTopLine(42);
        error.setMessage("boom");
        return error;
    }
}

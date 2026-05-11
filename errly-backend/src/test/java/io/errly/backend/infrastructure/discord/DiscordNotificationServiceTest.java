package io.errly.backend.infrastructure.discord;

import io.errly.backend.domain.DiscordConnection;
import io.errly.backend.domain.ErrorAnalysisStatus;
import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.Project;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.mockito.ArgumentMatchers.eq;
import static org.assertj.core.api.Assertions.assertThat;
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
    void formatsNewErrorAlertWithSameSectionsAsSlack() {
        DiscordConnection connection = connection();
        Project project = project();
        ErrorDocument error = error();

        service.sendNewErrorAlert(project, error, connection);

        verify(discordApiClient).postMessage(
                eq("discord-access-token"),
                eq("D1"),
                eq("""
                *[Errly] Novo erro*
                *Projeto* Checkout API

                *Excecao*
                java.lang.IllegalStateException

                *Localizacao*
                CheckoutService.java -> CheckoutService -> charge() - linha 42

                *Mensagem*
                boom

                _AI analysis_
                *Category of your error:*
                External dependency

                *What is this error and why did it happen?:*
                The checkout flow is receiving an invalid response from the pricing service.

                *Use this prompt in your AI agent to investigate and fix the error:*
                Trace the pricing integration, inspect the response contract, and verify timeout or schema regressions.

                *Ver no dashboard*
                https://app.errly.io/errors/err-1""")
        );
    }

    @Test
    void fallsBackToUnavailableAnalysisWhenDashboardAnalysisIsMissing() {
        DiscordConnection connection = connection();
        Project project = project();
        ErrorDocument error = error();
        error.setAnalysisStatus(ErrorAnalysisStatus.FAILED);
        error.setAnalysisCategory(null);
        error.setAnalysisExplanation(null);
        error.setAnalysisInvestigationPrompt(null);
        error.setAnalysis(null);

        service.sendSpikeAlert(project, error, connection);

        ArgumentCaptor<String> message = ArgumentCaptor.forClass(String.class);
        verify(discordApiClient).postMessage(eq("discord-access-token"), eq("D1"), message.capture());
        assertThat(message.getValue()).contains("_AI analysis_\nAnalysis unavailable.");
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
        error.setAnalysisStatus(ErrorAnalysisStatus.COMPLETED);
        error.setAnalysisCategory("External dependency");
        error.setAnalysisExplanation("The checkout flow is receiving an invalid response from the pricing service.");
        error.setAnalysisInvestigationPrompt("Trace the pricing integration, inspect the response contract, and verify timeout or schema regressions.");
        return error;
    }
}

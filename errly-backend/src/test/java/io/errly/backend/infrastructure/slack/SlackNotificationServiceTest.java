package io.errly.backend.infrastructure.slack;

import io.errly.backend.domain.ErrorAnalysisStatus;
import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.Project;
import io.errly.backend.domain.SlackWorkspaceConnection;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class SlackNotificationServiceTest {

    SlackApiClient slackApiClient;
    SlackNotificationService service;

    @BeforeEach
    void setUp() {
        slackApiClient = mock(SlackApiClient.class);
        service = new SlackNotificationService(slackApiClient);
        ReflectionTestUtils.setField(service, "baseUrl", "https://app.errly.test");
    }

    @Test
    void formatsNewErrorAlertWithSameSectionsAsEmailTemplate() {
        Project project = project();
        ErrorDocument error = error();
        SlackWorkspaceConnection connection = connection();

        service.sendNewErrorAlert(project, error, connection);

        verify(slackApiClient).postMessage(
                "xoxb-token",
                "C123",
                """
                [Errly] Novo erro
                Projeto: Checkout API

                Resumo:
                Um novo erro foi detectado na aplicacao.

                Excecao:
                java.lang.IllegalStateException

                Localizacao:
                CheckoutService.java -> CheckoutService -> calculateTotal() - linha 42

                Mensagem:
                boom

                AI analysis:
                Category of your error:
                External dependency

                What this error is and why it happens:
                The checkout flow is receiving an invalid response from the pricing service.

                Use this prompt in your AI agent to investigate and fix the error.:
                Trace the pricing integration, inspect the response contract, and verify timeout or schema regressions.

                Ver no dashboard:
                https://app.errly.test/errors/err-1""");
    }

    @Test
    void formatsResolvedReturnedAlertWithConsistentStructure() {
        Project project = project();
        ErrorDocument error = error();
        SlackWorkspaceConnection connection = connection();

        service.sendResolvedReturnedAlert(project, error, connection);

        ArgumentCaptor<String> message = ArgumentCaptor.forClass(String.class);
        verify(slackApiClient).postMessage(eq("xoxb-token"), eq("C123"), message.capture());
        assertThat(message.getValue()).contains("[Errly] Erro resolvido voltou");
        assertThat(message.getValue()).contains("Resumo:\nUm erro marcado como resolvido voltou a ocorrer.");
        assertThat(message.getValue()).contains("Excecao:\njava.lang.IllegalStateException");
        assertThat(message.getValue()).contains("AI analysis:\nCategory of your error:\nExternal dependency");
        assertThat(message.getValue()).contains("Ver no dashboard:\nhttps://app.errly.test/errors/err-1");
    }

    @Test
    void fallsBackToUnavailableAnalysisWhenDashboardAnalysisIsMissing() {
        Project project = project();
        ErrorDocument error = error();
        error.setAnalysisStatus(ErrorAnalysisStatus.FAILED);
        error.setAnalysisCategory(null);
        error.setAnalysisExplanation(null);
        error.setAnalysisInvestigationPrompt(null);
        error.setAnalysis(null);
        SlackWorkspaceConnection connection = connection();

        service.sendSpikeAlert(project, error, connection);

        ArgumentCaptor<String> message = ArgumentCaptor.forClass(String.class);
        verify(slackApiClient).postMessage(eq("xoxb-token"), eq("C123"), message.capture());
        assertThat(message.getValue()).contains("AI analysis:\nAnalysis unavailable.");
    }

    private Project project() {
        Project project = new Project();
        project.setName("Checkout API");
        project.setSlackChannelId("C123");
        return project;
    }

    private ErrorDocument error() {
        ErrorDocument error = new ErrorDocument();
        error.setId("err-1");
        error.setExceptionClass("java.lang.IllegalStateException");
        error.setMessage("boom");
        error.setTopClass("io.errly.demo.CheckoutService");
        error.setTopMethod("calculateTotal");
        error.setTopLine(42);
        error.setAnalysisStatus(ErrorAnalysisStatus.COMPLETED);
        error.setAnalysisCategory("External dependency");
        error.setAnalysisExplanation("The checkout flow is receiving an invalid response from the pricing service.");
        error.setAnalysisInvestigationPrompt("Trace the pricing integration, inspect the response contract, and verify timeout or schema regressions.");
        return error;
    }

    private SlackWorkspaceConnection connection() {
        SlackWorkspaceConnection connection = new SlackWorkspaceConnection();
        connection.setBotAccessToken("xoxb-token");
        return connection;
    }
}

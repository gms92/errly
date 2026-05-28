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
                *[Errly] New error*
                *Project* Checkout API

                *Exception*
                java.lang.IllegalStateException

                *Location*
                CheckoutService.java -> CheckoutService -> calculateTotal() - line 42

                *Message*
                boom

                _AI analysis_
                *Category of your error:*
                External dependency

                *What is this error and why did it happen?:*
                The checkout flow is receiving an invalid response from the pricing service.

                *Use this prompt in your AI agent to investigate and fix the error:*
                Trace the pricing integration, inspect the response contract, and verify timeout or schema regressions.

                *View in dashboard*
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
        assertThat(message.getValue()).contains("*[Errly] Resolved error returned*");
        assertThat(message.getValue()).doesNotContain("Resumo:");
        assertThat(message.getValue()).contains("*Exception*\njava.lang.IllegalStateException");
        assertThat(message.getValue()).contains("_AI analysis_\n*Category of your error:*\nExternal dependency");
        assertThat(message.getValue()).contains("*View in dashboard*\nhttps://app.errly.test/errors/err-1");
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
        assertThat(message.getValue()).contains("_AI analysis_\nAnalysis unavailable.");
    }

    @Test
    void formatsClientInputErrorWithoutInvestigationPromptSection() {
        Project project = project();
        ErrorDocument error = error();
        error.setAnalysisCategory("Client Input Error");
        error.setAnalysisExplanation("The request failed because the client sent input that does not match the endpoint contract.");
        error.setAnalysisInvestigationPrompt(null);
        error.setClientInputLikelyCause("The request body likely contains a malformed value or a field with an invalid format.");
        error.setClientInputNextCheck("Review the endpoint contract and confirm the 4xx response explains the validation failure.");
        SlackWorkspaceConnection connection = connection();

        service.sendNewErrorAlert(project, error, connection);

        ArgumentCaptor<String> message = ArgumentCaptor.forClass(String.class);
        verify(slackApiClient).postMessage(eq("xoxb-token"), eq("C123"), message.capture());
        assertThat(message.getValue()).contains("*Category of your error:*\nClient Input Error");
        assertThat(message.getValue()).contains("*Likely cause:*\nThe request body likely contains a malformed value or a field with an invalid format.");
        assertThat(message.getValue()).contains("*Next check:*\nReview the endpoint contract and confirm the 4xx response explains the validation failure.");
        assertThat(message.getValue()).doesNotContain("Use this prompt in your AI agent to investigate and fix the error");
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

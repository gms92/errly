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

                *What is it:*
                The checkout flow fails while calling the pricing service.

                *Why it happened:*
                The pricing service is returning an invalid response for the expected contract.

                *Investigation prompt:*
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
        error.setWhatIsIt(null);
        error.setWhyItHappened(null);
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
        error.setWhatIsIt("The request failed validation.");
        error.setWhyItHappened("The client sent input that does not match the endpoint contract.");
        error.setAnalysisInvestigationPrompt(null);
        SlackWorkspaceConnection connection = connection();

        service.sendNewErrorAlert(project, error, connection);

        ArgumentCaptor<String> message = ArgumentCaptor.forClass(String.class);
        verify(slackApiClient).postMessage(eq("xoxb-token"), eq("C123"), message.capture());
        assertThat(message.getValue()).contains("*Category of your error:*\nClient Input Error");
        assertThat(message.getValue()).contains("*What is it:*\nThe request failed validation.");
        assertThat(message.getValue()).contains("*Why it happened:*\nThe client sent input that does not match the endpoint contract.");
        assertThat(message.getValue()).doesNotContain("Investigation prompt");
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
        error.setWhatIsIt("The checkout flow fails while calling the pricing service.");
        error.setWhyItHappened("The pricing service is returning an invalid response for the expected contract.");
        error.setAnalysisInvestigationPrompt("Trace the pricing integration, inspect the response contract, and verify timeout or schema regressions.");
        return error;
    }

    private SlackWorkspaceConnection connection() {
        SlackWorkspaceConnection connection = new SlackWorkspaceConnection();
        connection.setBotAccessToken("xoxb-token");
        return connection;
    }
}

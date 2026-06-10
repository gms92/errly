package io.errly.backend.infrastructure.telegram;

import io.errly.backend.domain.ErrorAnalysisStatus;
import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.Project;
import io.errly.backend.domain.TelegramConnection;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

class TelegramNotificationServiceTest {

    TelegramApiClient telegramApiClient;
    TelegramNotificationService service;

    @BeforeEach
    void setUp() {
        telegramApiClient = mock(TelegramApiClient.class);
        service = new TelegramNotificationService(telegramApiClient);
        ReflectionTestUtils.setField(service, "baseUrl", "https://app.errly.test");
    }

    @Test
    void formatsNewErrorAlertWithSameSectionsAsSlackAndDiscord() {
        Project project = project();
        ErrorDocument error = error();
        TelegramConnection connection = connection();

        service.sendNewErrorAlert(project, error, connection);

        var textCaptor = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(telegramApiClient).sendMessage(org.mockito.ArgumentMatchers.eq("chat-1"), textCaptor.capture());
        String text = textCaptor.getValue();
        assertThat(text).isEqualTo("""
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
        verifyNoMoreInteractions(telegramApiClient);
    }

    @Test
    void formatsResolvedReturnedAlertWithConsistentStructure() {
        Project project = project();
        ErrorDocument error = error();
        TelegramConnection connection = connection();

        service.sendResolvedReturnedAlert(project, error, connection);

        var textCaptor = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(telegramApiClient).sendMessage(org.mockito.ArgumentMatchers.eq("chat-1"), textCaptor.capture());
        String body = textCaptor.getValue();
        assertThat(body).contains("*[Errly] Resolved error returned*");
        assertThat(body).contains("*Exception*\njava.lang.IllegalStateException");
        assertThat(body).contains("_AI analysis_\n*Category of your error:*\nExternal dependency");
        assertThat(body).contains("*View in dashboard*\nhttps://app.errly.test/errors/err-1");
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
        TelegramConnection connection = connection();

        service.sendSpikeAlert(project, error, connection);

        var textCaptor = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(telegramApiClient).sendMessage(org.mockito.ArgumentMatchers.eq("chat-1"), textCaptor.capture());
        assertThat(textCaptor.getValue()).contains("_AI analysis_\nAnalysis unavailable.");
    }

    @Test
    void formatsClientInputErrorWithoutInvestigationPromptSection() {
        Project project = project();
        ErrorDocument error = error();
        error.setAnalysisCategory("Client Input Error");
        error.setWhatIsIt("The request failed validation.");
        error.setWhyItHappened("The client sent input that does not match the endpoint contract.");
        error.setAnalysisInvestigationPrompt(null);
        TelegramConnection connection = connection();

        service.sendNewErrorAlert(project, error, connection);

        var textCaptor = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(telegramApiClient).sendMessage(org.mockito.ArgumentMatchers.eq("chat-1"), textCaptor.capture());
        String body = textCaptor.getValue();
        assertThat(body).contains("*Category of your error:*\nClient Input Error");
        assertThat(body).contains("*What is it:*\nThe request failed validation.");
        assertThat(body).contains("*Why it happened:*\nThe client sent input that does not match the endpoint contract.");
        assertThat(body).doesNotContain("Investigation prompt");
    }

    private Project project() {
        Project project = new Project();
        project.setName("Checkout API");
        project.setTelegramChatId("chat-1");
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

    private TelegramConnection connection() {
        TelegramConnection connection = new TelegramConnection();
        connection.setTelegramUserId("tg-1");
        return connection;
    }
}

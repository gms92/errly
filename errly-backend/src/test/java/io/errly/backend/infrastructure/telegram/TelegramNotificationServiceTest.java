package io.errly.backend.infrastructure.telegram;

import io.errly.backend.domain.ErrorAnalysisStatus;
import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.Project;
import io.errly.backend.domain.TelegramConnection;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.RestTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class TelegramNotificationServiceTest {

    RestTemplate restTemplate;
    TelegramNotificationService service;

    @BeforeEach
    void setUp() {
        restTemplate = mock(RestTemplate.class);
        service = new TelegramNotificationService(restTemplate, new TelegramProperties(true, "bot-token", "errly_bot", "https://telegram.test"));
        ReflectionTestUtils.setField(service, "baseUrl", "https://app.errly.test");
    }

    @Test
    void formatsNewErrorAlertWithSameSectionsAsSlackAndDiscord() {
        Project project = project();
        ErrorDocument error = error();
        TelegramConnection connection = connection();

        service.sendNewErrorAlert(project, error, connection);

        ArgumentCaptor<HttpEntity> request = ArgumentCaptor.forClass(HttpEntity.class);
        verify(restTemplate).postForEntity(eq("https://telegram.test/chats/chat-1/messages"), request.capture(), eq(Void.class));
        @SuppressWarnings("unchecked")
        String text = ((java.util.Map<String, String>) request.getValue().getBody()).get("text");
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

                *What is this error and why did it happen?:*
                The checkout flow is receiving an invalid response from the pricing service.

                *Use this prompt in your AI agent to investigate and fix the error:*
                Trace the pricing integration, inspect the response contract, and verify timeout or schema regressions.

                *View in dashboard*
                https://app.errly.test/errors/err-1""");
        HttpHeaders headers = request.getValue().getHeaders();
        assertThat(headers.getFirst(HttpHeaders.AUTHORIZATION)).isEqualTo("Bearer bot-token");
    }

    @Test
    void formatsResolvedReturnedAlertWithConsistentStructure() {
        Project project = project();
        ErrorDocument error = error();
        TelegramConnection connection = connection();

        service.sendResolvedReturnedAlert(project, error, connection);

        ArgumentCaptor<HttpEntity> request = ArgumentCaptor.forClass(HttpEntity.class);
        verify(restTemplate).postForEntity(eq("https://telegram.test/chats/chat-1/messages"), request.capture(), eq(Void.class));
        String body = String.valueOf(request.getValue().getBody());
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
        error.setAnalysisExplanation(null);
        error.setAnalysisInvestigationPrompt(null);
        error.setAnalysis(null);
        TelegramConnection connection = connection();

        service.sendSpikeAlert(project, error, connection);

        ArgumentCaptor<HttpEntity> request = ArgumentCaptor.forClass(HttpEntity.class);
        verify(restTemplate).postForEntity(eq("https://telegram.test/chats/chat-1/messages"), request.capture(), eq(Void.class));
        assertThat(String.valueOf(request.getValue().getBody())).contains("_AI analysis_\nAnalysis unavailable.");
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
        TelegramConnection connection = connection();

        service.sendNewErrorAlert(project, error, connection);

        ArgumentCaptor<HttpEntity> request = ArgumentCaptor.forClass(HttpEntity.class);
        verify(restTemplate).postForEntity(eq("https://telegram.test/chats/chat-1/messages"), request.capture(), eq(Void.class));
        String body = String.valueOf(request.getValue().getBody());
        assertThat(body).contains("*Category of your error:*\nClient Input Error");
        assertThat(body).contains("*Likely cause:*\nThe request body likely contains a malformed value or a field with an invalid format.");
        assertThat(body).contains("*Next check:*\nReview the endpoint contract and confirm the 4xx response explains the validation failure.");
        assertThat(body).doesNotContain("Use this prompt in your AI agent to investigate and fix the error");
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
        error.setAnalysisExplanation("The checkout flow is receiving an invalid response from the pricing service.");
        error.setAnalysisInvestigationPrompt("Trace the pricing integration, inspect the response contract, and verify timeout or schema regressions.");
        return error;
    }

    private TelegramConnection connection() {
        TelegramConnection connection = new TelegramConnection();
        connection.setTelegramUserId("tg-1");
        return connection;
    }
}

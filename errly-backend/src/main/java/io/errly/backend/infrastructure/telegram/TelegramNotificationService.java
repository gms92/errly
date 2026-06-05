package io.errly.backend.infrastructure.telegram;

import io.errly.backend.domain.ErrorAnalysisCategories;
import io.errly.backend.domain.ErrorAnalysisStatus;
import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.Project;
import io.errly.backend.domain.TelegramConnection;
import io.errly.backend.domain.port.TelegramNotificationPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.Map;

@Service
public class TelegramNotificationService implements TelegramNotificationPort {

    private static final Logger log = LoggerFactory.getLogger(TelegramNotificationService.class);

    private final RestTemplate restTemplate;
    private final TelegramProperties properties;

    @Value("${app.base-url}")
    private String baseUrl;

    public TelegramNotificationService(RestTemplate restTemplate, TelegramProperties properties) {
        this.restTemplate = restTemplate;
        this.properties = properties;
    }

    @Override
    public void sendNewErrorAlert(Project project, ErrorDocument error, TelegramConnection connection) {
        send(connection, project.getTelegramChatId(), formatErrorAlert("New error", project, error));
    }

    @Override
    public void sendSpikeAlert(Project project, ErrorDocument error, TelegramConnection connection) {
        send(connection, project.getTelegramChatId(), formatErrorAlert("Spike detected", project, error));
    }

    @Override
    public void sendResolvedReturnedAlert(Project project, ErrorDocument error, TelegramConnection connection) {
        send(connection, project.getTelegramChatId(), formatErrorAlert("Resolved error returned", project, error));
    }

    private void send(TelegramConnection connection, String chatId, String text) {
        log.info("Preparing Telegram message send telegramUserId={} username={} chatId={} textLength={}",
                connection.getTelegramUserId(), connection.getTelegramUsername(), chatId, text != null ? text.length() : 0);
        restTemplate.postForEntity(
                properties.baseUrl() + "/chats/" + chatId + "/messages",
                new HttpEntity<>(Map.of("text", text.strip()), headers()),
                Void.class
        );
        log.info("Telegram message send completed telegramUserId={} chatId={}", connection.getTelegramUserId(), chatId);
    }

    private HttpHeaders headers() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (properties.botToken() != null && !properties.botToken().isBlank()) {
            headers.setBearerAuth(properties.botToken());
        }
        return headers;
    }

    private String formatErrorAlert(String title, Project project, ErrorDocument error) {
        return """
                *[Errly] %s*
                *Project* %s

                *Exception*
                %s

                *Location*
                %s

                *Message*
                %s

                %s

                *View in dashboard*
                %s/errors/%s
                """.formatted(
                title,
                safe(project.getName()),
                safe(error.getExceptionClass()),
                formatErrorLocation(error),
                safe(error.getMessage()),
                formatAiAnalysis(error),
                baseUrl,
                safe(error.getId())
        );
    }

    private String formatAiAnalysis(ErrorDocument error) {
        if (hasStructuredAnalysis(error)) {
            StringBuilder text = new StringBuilder("_AI analysis_\n");
            boolean hasPreviousSection = false;
            hasPreviousSection = appendSection(text, "Category of your error", error.getAnalysisCategory(), hasPreviousSection);
            hasPreviousSection = appendSection(text, "What is this error and why did it happen?", error.getAnalysisExplanation(), hasPreviousSection);
            if (isClientInputError(error)) {
                hasPreviousSection = appendSection(text, "Likely cause", error.getClientInputLikelyCause(), hasPreviousSection);
                appendSection(text, "Next check", error.getClientInputNextCheck(), hasPreviousSection);
            } else {
                appendSection(text, "Use this prompt in your AI agent to investigate and fix the error", error.getAnalysisInvestigationPrompt(), hasPreviousSection);
            }
            return text.toString().stripTrailing();
        }
        if (hasText(error.getAnalysis())) {
            return """
                    _AI analysis_
                    %s
                    """.formatted(error.getAnalysis()).stripTrailing();
        }
        return """
                _AI analysis_
                Analysis unavailable.
                """.stripTrailing();
    }

    private String formatErrorLocation(ErrorDocument error) {
        String shortClass = shortClassName(error.getTopClass());
        return "%s.java -> %s -> %s() - line %s".formatted(
                shortClass,
                shortClass,
                safeOrFallback(error.getTopMethod(), "-"),
                error.getTopLine() > 0 ? error.getTopLine() : "-"
        );
    }

    private String shortClassName(String fqcn) {
        if (fqcn == null || fqcn.isBlank()) {
            return "-";
        }
        int separator = fqcn.lastIndexOf('.');
        return separator >= 0 ? fqcn.substring(separator + 1) : fqcn;
    }

    private boolean hasStructuredAnalysis(ErrorDocument error) {
        ErrorAnalysisStatus status = error.getAnalysisStatus();
        if (status == ErrorAnalysisStatus.FAILED || status == ErrorAnalysisStatus.SKIPPED) {
            return false;
        }
        return hasText(error.getAnalysisExplanation())
                || hasText(error.getAnalysisInvestigationPrompt())
                || (isClientInputError(error)
                && (hasText(error.getClientInputLikelyCause()) || hasText(error.getClientInputNextCheck())));
    }

    private boolean isClientInputError(ErrorDocument error) {
        return ErrorAnalysisCategories.CLIENT_INPUT_ERROR.equals(error.getAnalysisCategory());
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private boolean appendSection(StringBuilder text, String title, String value, boolean hasPreviousSection) {
        if (!hasText(value)) {
            return hasPreviousSection;
        }
        if (hasPreviousSection) {
            text.append("\n\n");
        }
        text.append("*").append(title).append(":*").append("\n").append(value);
        return true;
    }

    private String safe(String value) {
        return safeOrFallback(value, "");
    }

    private String safeOrFallback(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }
}

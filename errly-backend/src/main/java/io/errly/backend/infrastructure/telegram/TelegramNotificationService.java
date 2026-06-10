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
import org.springframework.stereotype.Service;

@Service
public class TelegramNotificationService implements TelegramNotificationPort {

    private static final Logger log = LoggerFactory.getLogger(TelegramNotificationService.class);

    private final TelegramApiClient telegramApiClient;

    @Value("${app.base-url}")
    private String baseUrl;

    public TelegramNotificationService(TelegramApiClient telegramApiClient) {
        this.telegramApiClient = telegramApiClient;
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
        log.info("event=notification.send.started provider=telegram telegramUserId={} username={} chatId={} textLength={}",
                connection.getTelegramUserId(), connection.getTelegramUsername(), chatId, text != null ? text.length() : 0);
        telegramApiClient.sendMessage(chatId, text.strip());
        log.info("event=notification.send.completed provider=telegram telegramUserId={} chatId={}", connection.getTelegramUserId(), chatId);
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
            hasPreviousSection = appendSection(text, "What is it", error.getWhatIsIt(), hasPreviousSection);
            hasPreviousSection = appendSection(text, "Why it happened", error.getWhyItHappened(), hasPreviousSection);
            if (!isClientInputError(error)) {
                appendSection(text, "Investigation prompt", error.getAnalysisInvestigationPrompt(), hasPreviousSection);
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
        return hasText(error.getWhatIsIt())
                || hasText(error.getWhyItHappened())
                || hasText(error.getAnalysisInvestigationPrompt());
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

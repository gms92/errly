package io.errly.backend.infrastructure.discord;

import io.errly.backend.domain.DiscordConnection;
import io.errly.backend.domain.ErrorAnalysisStatus;
import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.Project;
import io.errly.backend.domain.port.DiscordNotificationPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class DiscordNotificationService implements DiscordNotificationPort {

    private static final Logger log = LoggerFactory.getLogger(DiscordNotificationService.class);

    private final DiscordApiClient discordApiClient;

    @Value("${app.base-url}")
    String baseUrl;

    public DiscordNotificationService(DiscordApiClient discordApiClient) {
        this.discordApiClient = discordApiClient;
    }

    @Override
    public void sendNewErrorAlert(Project project, ErrorDocument error, DiscordConnection connection) {
        send(connection, project.getDiscordChannelId(), formatErrorAlert(
                "Novo erro",
                project,
                error
        ));
    }

    @Override
    public void sendSpikeAlert(Project project, ErrorDocument error, DiscordConnection connection) {
        send(connection, project.getDiscordChannelId(), formatErrorAlert(
                "Spike detectado",
                project,
                error
        ));
    }

    @Override
    public void sendResolvedReturnedAlert(Project project, ErrorDocument error, DiscordConnection connection) {
        send(connection, project.getDiscordChannelId(), formatErrorAlert(
                "Erro resolvido voltou",
                project,
                error
        ));
    }

    private void send(DiscordConnection connection, String channelId, String text) {
        log.info("Preparing Discord message send discordUserId={} username={} channelId={} textLength={}",
                connection.getDiscordUserId(), connection.getUsername(), channelId, text != null ? text.length() : 0);
        discordApiClient.postMessage(connection.getAccessToken(), channelId, text.strip());
        log.info("Discord message send completed discordUserId={} channelId={}", connection.getDiscordUserId(), channelId);
    }

    private String formatErrorAlert(String title, Project project, ErrorDocument error) {
        return """
                *[Errly] %s*
                *Projeto* %s

                *Excecao*
                %s

                *Localizacao*
                %s

                *Mensagem*
                %s

                %s

                *Ver no dashboard*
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
            appendSection(text, "Use this prompt in your AI agent to investigate and fix the error", error.getAnalysisInvestigationPrompt(), hasPreviousSection);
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
        return "%s.java -> %s -> %s() - linha %s".formatted(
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

    private String safeOrFallback(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }

    private boolean hasStructuredAnalysis(ErrorDocument error) {
        ErrorAnalysisStatus status = error.getAnalysisStatus();
        if (status == ErrorAnalysisStatus.FAILED || status == ErrorAnalysisStatus.SKIPPED) {
            return false;
        }
        return hasText(error.getAnalysisExplanation()) || hasText(error.getAnalysisInvestigationPrompt());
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
}

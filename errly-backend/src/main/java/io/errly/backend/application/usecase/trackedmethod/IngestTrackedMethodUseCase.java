package io.errly.backend.application.usecase.trackedmethod;

import io.errly.backend.boundaries.IngestTrackedMethodRequest;
import io.errly.backend.application.usecase.alert.SendTrackedMethodAlertUseCase;
import io.errly.backend.domain.Plan;
import io.errly.backend.domain.TrackedMethodDocument;
import io.errly.backend.domain.TrackedMethodRecentError;
import io.errly.backend.domain.TrackedMethodTrend;
import io.errly.backend.domain.port.TrackedMethodRepositoryPort;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;

@Component
public class IngestTrackedMethodUseCase {

    private static final Duration TREND_WINDOW = Duration.ofHours(24);

    private final TrackedMethodRepositoryPort trackedMethodRepo;
    private final SendTrackedMethodAlertUseCase sendTrackedMethodAlert;

    public IngestTrackedMethodUseCase(TrackedMethodRepositoryPort trackedMethodRepo,
                                     SendTrackedMethodAlertUseCase sendTrackedMethodAlert) {
        this.trackedMethodRepo = trackedMethodRepo;
        this.sendTrackedMethodAlert = sendTrackedMethodAlert;
    }

    public record Input(String projectId, String userId, Plan plan, IngestTrackedMethodRequest payload) {}
    public record Output(TrackedMethodDocument document) {}

    public Output execute(Input input) {
        IngestTrackedMethodRequest payload = input.payload();
        validateStatus(payload.status());
        Instant timestamp = payload.timestamp();
        long durationMs = payload.durationMs();
        boolean error = "error".equals(payload.status());

        TrackedMethodDocument document = trackedMethodRepo
                .findByProjectIdAndClassNameAndMethodName(input.projectId(), payload.className(), payload.methodName())
                .orElseGet(TrackedMethodDocument::new);

        boolean isNew = document.getFirstSeenAt() == null;

        document.setProjectId(input.projectId());
        document.setGroup(payload.group());
        document.setClassName(payload.className());
        document.setMethodName(payload.methodName());
        document.setExecutionCount(document.getExecutionCount() + 1);
        document.setTotalDurationMs(document.getTotalDurationMs() + durationMs);
        document.setLastSeenAt(timestamp);

        if (isNew) {
            document.setFirstSeenAt(timestamp);
            document.setMinDurationMs(durationMs);
            document.setMaxDurationMs(durationMs);
        } else {
            if (document.getMinDurationMs() < 0L || durationMs < document.getMinDurationMs()) {
                document.setMinDurationMs(durationMs);
            }
            if (durationMs > document.getMaxDurationMs()) {
                document.setMaxDurationMs(durationMs);
            }
        }

        if (error) {
            document.setErrorCount(document.getErrorCount() + 1);
            document.getRecentErrors().add(0, new TrackedMethodRecentError(
                    timestamp,
                    durationMs,
                    payload.status(),
                    "execution failed"
            ));
            while (document.getRecentErrors().size() > 10) {
                document.getRecentErrors().remove(document.getRecentErrors().size() - 1);
            }
        }

        updateTrend(document.getTrend(), timestamp, error);

        TrackedMethodDocument saved = trackedMethodRepo.save(document);
        if (error) {
            sendTrackedMethodAlert.execute(new SendTrackedMethodAlertUseCase.Input(input.projectId(), saved));
        }
        return new Output(saved);
    }

    private void validateStatus(String status) {
        if (!"success".equals(status) && !"error".equals(status)) {
            throw new IllegalArgumentException("Unsupported tracked method status: " + status);
        }
    }

    private void updateTrend(TrackedMethodTrend trend, Instant timestamp, boolean error) {
        if (trend.getWindowStart() == null) {
            trend.setWindowStart(timestamp);
        }

        if (Duration.between(trend.getWindowStart(), timestamp).compareTo(TREND_WINDOW) >= 0) {
            trend.setPreviousWindowStart(trend.getWindowStart());
            trend.setPreviousWindowExecutions(trend.getCurrentWindowExecutions());
            trend.setPreviousWindowErrors(trend.getCurrentWindowErrors());
            trend.setWindowStart(timestamp);
            trend.setCurrentWindowExecutions(0L);
            trend.setCurrentWindowErrors(0L);
        }

        trend.setCurrentWindowExecutions(trend.getCurrentWindowExecutions() + 1);
        if (error) {
            trend.setCurrentWindowErrors(trend.getCurrentWindowErrors() + 1);
        }
    }
}

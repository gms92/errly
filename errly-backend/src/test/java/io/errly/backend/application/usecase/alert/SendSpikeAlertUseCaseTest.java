package io.errly.backend.application.usecase.alert;

import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.Project;
import io.errly.backend.domain.port.EmailNotificationPort;
import io.errly.backend.domain.port.ErrorDocumentRepositoryPort;
import io.errly.backend.domain.port.ProjectRepositoryPort;
import io.errly.backend.infrastructure.alert.AlertRateLimiter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

class SendSpikeAlertUseCaseTest {

    ProjectRepositoryPort projectRepo;
    ErrorDocumentRepositoryPort errorRepo;
    EmailNotificationPort emailService;
    AlertRateLimiter rateLimiter;
    SendSpikeAlertUseCase useCase;

    @BeforeEach
    void setUp() {
        projectRepo = mock(ProjectRepositoryPort.class);
        errorRepo = mock(ErrorDocumentRepositoryPort.class);
        emailService = mock(EmailNotificationPort.class);
        rateLimiter = mock(AlertRateLimiter.class);
        useCase = new SendSpikeAlertUseCase(projectRepo, errorRepo, emailService, rateLimiter);
    }

    private Project projectWithAlertsEnabled() {
        Project project = mock(Project.class);
        when(project.isAlertEmailsEnabled()).thenReturn(true);
        when(project.getAlertEmails()).thenReturn(List.of("dev@example.com"));
        return project;
    }

    @Test
    void sendsAlertWhenConditionsMet() {
        Project project = projectWithAlertsEnabled();
        when(projectRepo.findById("proj1")).thenReturn(Optional.of(project));
        when(rateLimiter.tryAcquire("proj1")).thenReturn(true);

        ErrorDocument error = new ErrorDocument();
        // no lastSpikeAlertAt set

        SendSpikeAlertUseCase.Output output = useCase.execute(new SendSpikeAlertUseCase.Input("proj1", error));

        assertThat(output).isNotNull();
        verify(emailService).sendSpikeAlert(project, error);
        verify(errorRepo).save(argThat(e -> e.getLastSpikeAlertAt() != null));
    }

    @Test
    void doesNothingWhenProjectNotFound() {
        when(projectRepo.findById("proj1")).thenReturn(Optional.empty());

        ErrorDocument error = new ErrorDocument();
        useCase.execute(new SendSpikeAlertUseCase.Input("proj1", error));

        verifyNoInteractions(emailService);
        verifyNoInteractions(errorRepo);
        verifyNoInteractions(rateLimiter);
    }

    @Test
    void doesNothingWhenCooldownNotElapsed() {
        Project project = projectWithAlertsEnabled();
        when(projectRepo.findById("proj1")).thenReturn(Optional.of(project));

        ErrorDocument error = new ErrorDocument();
        error.setLastSpikeAlertAt(Instant.now().minusSeconds(10 * 60)); // 10 minutes ago

        useCase.execute(new SendSpikeAlertUseCase.Input("proj1", error));

        verifyNoInteractions(emailService);
        verifyNoInteractions(errorRepo);
        verifyNoInteractions(rateLimiter);
    }

    @Test
    void sendsWhenCooldownElapsed() {
        Project project = projectWithAlertsEnabled();
        when(projectRepo.findById("proj1")).thenReturn(Optional.of(project));
        when(rateLimiter.tryAcquire("proj1")).thenReturn(true);

        ErrorDocument error = new ErrorDocument();
        error.setLastSpikeAlertAt(Instant.now().minusSeconds(31 * 60)); // 31 minutes ago

        useCase.execute(new SendSpikeAlertUseCase.Input("proj1", error));

        verify(emailService).sendSpikeAlert(project, error);
        verify(errorRepo).save(argThat(e -> e.getLastSpikeAlertAt() != null));
    }

    @Test
    void doesNothingWhenRateLimited() {
        Project project = projectWithAlertsEnabled();
        when(projectRepo.findById("proj1")).thenReturn(Optional.of(project));
        when(rateLimiter.tryAcquire("proj1")).thenReturn(false);

        ErrorDocument error = new ErrorDocument();

        useCase.execute(new SendSpikeAlertUseCase.Input("proj1", error));

        verifyNoInteractions(emailService);
        verifyNoInteractions(errorRepo);
    }
}

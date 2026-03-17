package io.errortracker.backend.service;

import io.errortracker.backend.domain.ErrorDocument;
import io.errortracker.backend.domain.Project;
import io.errortracker.backend.repository.ErrorDocumentRepository;
import io.errortracker.backend.repository.ProjectRepository;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.mockito.Mockito.*;

class AlertServiceTest {

    ProjectRepository projectRepo = mock(ProjectRepository.class);
    EmailService emailService = mock(EmailService.class);
    AlertRateLimiter rateLimiter = mock(AlertRateLimiter.class);
    ErrorDocumentRepository errorRepo = mock(ErrorDocumentRepository.class);

    AlertService alertService = new AlertService(projectRepo, emailService, rateLimiter, errorRepo);

    @Test
    void onNewError_sendsEmailWhenAlertsEnabled() {
        Project project = projectWithAlerts("proj-1", List.of("dev@example.com"));
        when(projectRepo.findById("proj-1")).thenReturn(Optional.of(project));
        when(rateLimiter.tryAcquire("proj-1")).thenReturn(true);

        ErrorDocument error = new ErrorDocument();
        alertService.onNewError("proj-1", error);

        verify(emailService).sendNewErrorAlert(project, error);
    }

    @Test
    void onNewError_doesNotSendWhenAlertsDisabled() {
        Project project = new Project();
        project.setAlertEmailsEnabled(false);
        when(projectRepo.findById("proj-1")).thenReturn(Optional.of(project));

        alertService.onNewError("proj-1", new ErrorDocument());

        verifyNoInteractions(emailService);
        verifyNoInteractions(rateLimiter);
    }

    @Test
    void onNewError_doesNotSendWhenRateLimitExceeded() {
        Project project = projectWithAlerts("proj-1", List.of("dev@example.com"));
        when(projectRepo.findById("proj-1")).thenReturn(Optional.of(project));
        when(rateLimiter.tryAcquire("proj-1")).thenReturn(false);

        alertService.onNewError("proj-1", new ErrorDocument());

        verifyNoInteractions(emailService);
    }

    @Test
    void onSpike_sendsEmailWhenNoPreviousAlert() {
        Project project = projectWithAlerts("proj-1", List.of("dev@example.com"));
        when(projectRepo.findById("proj-1")).thenReturn(Optional.of(project));
        when(rateLimiter.tryAcquire("proj-1")).thenReturn(true);

        ErrorDocument error = new ErrorDocument(); // lastSpikeAlertAt == null
        error.setId("err-1");
        alertService.onSpike("proj-1", error);

        verify(emailService).sendSpikeAlert(project, error);
        verify(errorRepo).save(error);
    }

    @Test
    void onSpike_doesNotSendWithinCooldown() {
        Project project = projectWithAlerts("proj-1", List.of("dev@example.com"));
        when(projectRepo.findById("proj-1")).thenReturn(Optional.of(project));

        ErrorDocument error = new ErrorDocument();
        error.setLastSpikeAlertAt(Instant.now().minusSeconds(60)); // 1 minute ago, within 30min cooldown
        alertService.onSpike("proj-1", error);

        verifyNoInteractions(emailService);
        verifyNoInteractions(rateLimiter);
    }

    @Test
    void onSpike_sendsAfterCooldownExpired() {
        Project project = projectWithAlerts("proj-1", List.of("dev@example.com"));
        when(projectRepo.findById("proj-1")).thenReturn(Optional.of(project));
        when(rateLimiter.tryAcquire("proj-1")).thenReturn(true);

        ErrorDocument error = new ErrorDocument();
        error.setId("err-1");
        error.setLastSpikeAlertAt(Instant.now().minusSeconds(1900)); // 31+ minutes ago
        alertService.onSpike("proj-1", error);

        verify(emailService).sendSpikeAlert(project, error);
        verify(errorRepo).save(error);
    }

    private Project projectWithAlerts(String id, List<String> emails) {
        Project p = new Project();
        p.setAlertEmailsEnabled(true);
        p.setAlertEmails(emails);
        return p;
    }
}

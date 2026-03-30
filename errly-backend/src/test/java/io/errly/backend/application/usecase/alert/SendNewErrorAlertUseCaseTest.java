package io.errly.backend.application.usecase.alert;

import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.Project;
import io.errly.backend.domain.port.EmailNotificationPort;
import io.errly.backend.domain.port.ProjectRepositoryPort;
import io.errly.backend.infrastructure.alert.AlertRateLimiter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class SendNewErrorAlertUseCaseTest {

    ProjectRepositoryPort projectRepo;
    EmailNotificationPort emailService;
    AlertRateLimiter rateLimiter;
    SendNewErrorAlertUseCase useCase;

    @BeforeEach
    void setUp() {
        projectRepo = mock(ProjectRepositoryPort.class);
        emailService = mock(EmailNotificationPort.class);
        rateLimiter = mock(AlertRateLimiter.class);
        useCase = new SendNewErrorAlertUseCase(projectRepo, emailService, rateLimiter);
    }

    @Test
    void sendsAlertWhenConditionsMet() {
        Project project = mock(Project.class);
        when(project.isAlertEmailsEnabled()).thenReturn(true);
        when(project.getAlertEmails()).thenReturn(List.of("dev@example.com"));
        when(projectRepo.findById("proj1")).thenReturn(Optional.of(project));
        when(rateLimiter.tryAcquire("proj1")).thenReturn(true);

        ErrorDocument error = new ErrorDocument();
        SendNewErrorAlertUseCase.Output output = useCase.execute(new SendNewErrorAlertUseCase.Input("proj1", error));

        assertThat(output).isNotNull();
        verify(emailService).sendNewErrorAlert(project, error);
    }

    @Test
    void doesNothingWhenProjectNotFound() {
        when(projectRepo.findById("proj1")).thenReturn(Optional.empty());

        ErrorDocument error = new ErrorDocument();
        useCase.execute(new SendNewErrorAlertUseCase.Input("proj1", error));

        verifyNoInteractions(emailService);
        verifyNoInteractions(rateLimiter);
    }

    @Test
    void doesNothingWhenAlertsDisabled() {
        Project project = mock(Project.class);
        when(project.isAlertEmailsEnabled()).thenReturn(false);
        when(projectRepo.findById("proj1")).thenReturn(Optional.of(project));

        ErrorDocument error = new ErrorDocument();
        useCase.execute(new SendNewErrorAlertUseCase.Input("proj1", error));

        verifyNoInteractions(emailService);
        verifyNoInteractions(rateLimiter);
    }

    @Test
    void doesNothingWhenNoAlertEmails() {
        Project project = mock(Project.class);
        when(project.isAlertEmailsEnabled()).thenReturn(true);
        when(project.getAlertEmails()).thenReturn(List.of());
        when(projectRepo.findById("proj1")).thenReturn(Optional.of(project));

        ErrorDocument error = new ErrorDocument();
        useCase.execute(new SendNewErrorAlertUseCase.Input("proj1", error));

        verifyNoInteractions(emailService);
        verifyNoInteractions(rateLimiter);
    }

    @Test
    void doesNothingWhenRateLimited() {
        Project project = mock(Project.class);
        when(project.isAlertEmailsEnabled()).thenReturn(true);
        when(project.getAlertEmails()).thenReturn(List.of("dev@example.com"));
        when(projectRepo.findById("proj1")).thenReturn(Optional.of(project));
        when(rateLimiter.tryAcquire("proj1")).thenReturn(false);

        ErrorDocument error = new ErrorDocument();
        useCase.execute(new SendNewErrorAlertUseCase.Input("proj1", error));

        verifyNoInteractions(emailService);
    }
}

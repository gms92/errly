package io.errly.backend.application.usecase.alert;

import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.Project;
import io.errly.backend.domain.port.EmailNotificationPort;
import io.errly.backend.domain.port.ProjectRepositoryPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.mockito.Mockito.*;

class SendResolvedReturnedAlertUseCaseTest {

    ProjectRepositoryPort projectRepo;
    EmailNotificationPort emailService;
    SendResolvedReturnedAlertUseCase useCase;

    @BeforeEach
    void setUp() {
        projectRepo = mock(ProjectRepositoryPort.class);
        emailService = mock(EmailNotificationPort.class);
        useCase = new SendResolvedReturnedAlertUseCase(projectRepo, emailService);
    }

    private Project projectWithAlerts(String id, boolean alertsEnabled, List<String> emails) {
        Project p = new Project();
        try {
            var f = Project.class.getDeclaredField("id");
            f.setAccessible(true);
            f.set(p, id);
        } catch (Exception e) { throw new RuntimeException(e); }
        p.setAlertEmailsEnabled(alertsEnabled);
        p.setAlertEmails(emails);
        return p;
    }

    @Test
    void envia_email_quando_projeto_tem_alertas_configurados() {
        Project project = projectWithAlerts("proj1", true, List.of("dev@app.com"));
        ErrorDocument error = new ErrorDocument();
        when(projectRepo.findById("proj1")).thenReturn(Optional.of(project));
        useCase.execute(new SendResolvedReturnedAlertUseCase.Input("proj1", error));
        verify(emailService).sendResolvedReturnedAlert(project, error);
    }

    @Test
    void nao_envia_quando_projeto_nao_encontrado() {
        when(projectRepo.findById("nope")).thenReturn(Optional.empty());
        useCase.execute(new SendResolvedReturnedAlertUseCase.Input("nope", new ErrorDocument()));
        verify(emailService, never()).sendResolvedReturnedAlert(any(), any());
    }

    @Test
    void nao_envia_quando_alertas_desabilitados() {
        Project project = projectWithAlerts("proj1", false, List.of("dev@app.com"));
        when(projectRepo.findById("proj1")).thenReturn(Optional.of(project));
        useCase.execute(new SendResolvedReturnedAlertUseCase.Input("proj1", new ErrorDocument()));
        verify(emailService, never()).sendResolvedReturnedAlert(any(), any());
    }

    @Test
    void nao_envia_quando_lista_de_emails_vazia() {
        Project project = projectWithAlerts("proj1", true, List.of());
        when(projectRepo.findById("proj1")).thenReturn(Optional.of(project));
        useCase.execute(new SendResolvedReturnedAlertUseCase.Input("proj1", new ErrorDocument()));
        verify(emailService, never()).sendResolvedReturnedAlert(any(), any());
    }
}

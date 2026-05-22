package io.errly.backend.application.usecase.alert;

import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.Project;
import io.errly.backend.domain.port.ProjectRepositoryPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.mockito.Mockito.*;

class SendResolvedReturnedAlertUseCaseTest {

    ProjectRepositoryPort projectRepo;
    ProjectAlertNotifier notifier;
    SendResolvedReturnedAlertUseCase useCase;

    @BeforeEach
    void setUp() {
        projectRepo = mock(ProjectRepositoryPort.class);
        notifier = mock(ProjectAlertNotifier.class);
        useCase = new SendResolvedReturnedAlertUseCase(projectRepo, notifier);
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
        when(projectRepo.findByIdWithAlertEmails("proj1")).thenReturn(Optional.of(project));
        useCase.execute(new SendResolvedReturnedAlertUseCase.Input("proj1", error));
        verify(notifier).notifyResolvedReturned(project, error);
    }

    @Test
    void nao_envia_quando_projeto_nao_encontrado() {
        when(projectRepo.findByIdWithAlertEmails("nope")).thenReturn(Optional.empty());
        useCase.execute(new SendResolvedReturnedAlertUseCase.Input("nope", new ErrorDocument()));
        verifyNoInteractions(notifier);
    }

    @Test
    void nao_envia_quando_alertas_desabilitados() {
        Project project = projectWithAlerts("proj1", false, List.of("dev@app.com"));
        when(projectRepo.findByIdWithAlertEmails("proj1")).thenReturn(Optional.of(project));
        useCase.execute(new SendResolvedReturnedAlertUseCase.Input("proj1", new ErrorDocument()));
        verifyNoInteractions(notifier);
    }

    @Test
    void nao_envia_quando_lista_de_emails_vazia() {
        Project project = projectWithAlerts("proj1", true, List.of());
        when(projectRepo.findByIdWithAlertEmails("proj1")).thenReturn(Optional.of(project));
        useCase.execute(new SendResolvedReturnedAlertUseCase.Input("proj1", new ErrorDocument()));
        verifyNoInteractions(notifier);
    }

    @Test
    void envia_quando_apenas_discord_esta_configurado() {
        Project project = projectWithAlerts("proj1", false, List.of());
        project.setSlackAlertsEnabled(false);
        project.setDiscordAlertsEnabled(true);
        project.setDiscordChannelId("D456");
        when(projectRepo.findByIdWithAlertEmails("proj1")).thenReturn(Optional.of(project));

        ErrorDocument error = new ErrorDocument();
        useCase.execute(new SendResolvedReturnedAlertUseCase.Input("proj1", error));

        verify(notifier).notifyResolvedReturned(project, error);
    }
}

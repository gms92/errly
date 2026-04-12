package io.errly.backend.application.usecase.alert;

import io.errly.backend.domain.Project;
import io.errly.backend.domain.TrackedMethodDocument;
import io.errly.backend.domain.TrackedMethodRecentError;
import io.errly.backend.domain.User;
import io.errly.backend.domain.port.EmailNotificationPort;
import io.errly.backend.domain.port.ProjectRepositoryPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class SendTrackedMethodAlertUseCaseTest {

    ProjectRepositoryPort projectRepo;
    EmailNotificationPort emailService;
    SendTrackedMethodAlertUseCase useCase;

    @BeforeEach
    void setUp() {
        projectRepo = mock(ProjectRepositoryPort.class);
        emailService = mock(EmailNotificationPort.class);
        useCase = new SendTrackedMethodAlertUseCase(projectRepo, emailService);
    }

    private Project projectWithTrackedAlerts(String id, boolean alertsEnabled, List<String> emails) {
        Project project = new Project();
        project.setTrackedMethodAlertEmailsEnabled(alertsEnabled);
        project.setAlertEmails(emails);
        User user = new User();
        user.setEmail("owner@test.com");
        try {
            var field = User.class.getDeclaredField("id");
            field.setAccessible(true);
            field.set(user, "user-1");
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        project.setUser(user);
        return project;
    }

    private TrackedMethodDocument trackedMethod(String id) {
        TrackedMethodDocument trackedMethod = new TrackedMethodDocument();
        trackedMethod.setId(id);
        trackedMethod.setClassName("io.errly.demo.CheckoutService");
        trackedMethod.setMethodName("calculateTotal");
        trackedMethod.setGroup("checkout");
        trackedMethod.setExecutionCount(4L);
        trackedMethod.setErrorCount(2L);
        trackedMethod.setRecentErrors(List.of(new TrackedMethodRecentError(
                Instant.parse("2026-04-11T12:00:00Z"),
                42L,
                "error",
                "execution failed"
        )));
        return trackedMethod;
    }

    @Test
    void sendsAlertWhenProjectHasTrackedMethodAlertsEnabled() {
        Project project = projectWithTrackedAlerts("proj-1", true, List.of("dev@app.com"));
        when(projectRepo.findById("proj-1")).thenReturn(Optional.of(project));

        TrackedMethodDocument trackedMethod = trackedMethod("tm-1");
        useCase.execute(new SendTrackedMethodAlertUseCase.Input("proj-1", trackedMethod));

        verify(emailService).sendTrackedMethodAlert(project, trackedMethod);
    }

    @Test
    void doesNothingWhenProjectMissing() {
        when(projectRepo.findById("missing")).thenReturn(Optional.empty());

        useCase.execute(new SendTrackedMethodAlertUseCase.Input("missing", trackedMethod("tm-1")));

        verifyNoInteractions(emailService);
    }

    @Test
    void doesNothingWhenTrackedMethodAlertsDisabled() {
        Project project = projectWithTrackedAlerts("proj-1", false, List.of("dev@app.com"));
        when(projectRepo.findById("proj-1")).thenReturn(Optional.of(project));

        useCase.execute(new SendTrackedMethodAlertUseCase.Input("proj-1", trackedMethod("tm-1")));

        verifyNoInteractions(emailService);
    }

    @Test
    void doesNothingWhenRecipientListEmpty() {
        Project project = projectWithTrackedAlerts("proj-1", true, List.of());
        when(projectRepo.findById("proj-1")).thenReturn(Optional.of(project));

        useCase.execute(new SendTrackedMethodAlertUseCase.Input("proj-1", trackedMethod("tm-1")));

        verifyNoInteractions(emailService);
    }
}

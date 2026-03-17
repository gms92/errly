package io.errortracker.backend.service;

import io.errortracker.backend.domain.ErrorDocument;
import io.errortracker.backend.domain.Project;
import io.errortracker.backend.repository.ErrorDocumentRepository;
import io.errortracker.backend.repository.ProjectRepository;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;

@Service
public class AlertService {

    private static final Duration SPIKE_COOLDOWN = Duration.ofMinutes(30);

    private final ProjectRepository projectRepo;
    private final EmailService emailService;
    private final AlertRateLimiter rateLimiter;
    private final ErrorDocumentRepository errorRepo;

    public AlertService(ProjectRepository projectRepo, EmailService emailService,
                        AlertRateLimiter rateLimiter, ErrorDocumentRepository errorRepo) {
        this.projectRepo = projectRepo;
        this.emailService = emailService;
        this.rateLimiter = rateLimiter;
        this.errorRepo = errorRepo;
    }

    public void onNewError(String projectId, ErrorDocument error) {
        Project project = projectRepo.findById(projectId).orElse(null);
        if (project == null || !project.isAlertEmailsEnabled() || project.getAlertEmails().isEmpty()) return;
        if (!rateLimiter.tryAcquire(projectId)) return;
        emailService.sendNewErrorAlert(project, error);
    }

    public void onSpike(String projectId, ErrorDocument error) {
        Project project = projectRepo.findById(projectId).orElse(null);
        if (project == null || !project.isAlertEmailsEnabled() || project.getAlertEmails().isEmpty()) return;

        Instant lastAlert = error.getLastSpikeAlertAt();
        if (lastAlert != null && Duration.between(lastAlert, Instant.now()).compareTo(SPIKE_COOLDOWN) < 0) return;

        if (!rateLimiter.tryAcquire(projectId)) return;

        emailService.sendSpikeAlert(project, error);
        error.setLastSpikeAlertAt(Instant.now());
        errorRepo.save(error);
    }
}

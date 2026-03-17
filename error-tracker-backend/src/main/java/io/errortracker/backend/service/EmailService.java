package io.errortracker.backend.service;

import io.errortracker.backend.domain.ErrorDocument;
import io.errortracker.backend.domain.Project;
import org.springframework.stereotype.Service;

@Service
public class EmailService {
    public void sendNewErrorAlert(Project project, ErrorDocument error) {}
    public void sendSpikeAlert(Project project, ErrorDocument error) {}
}

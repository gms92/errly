package io.errortracker.backend.service;

import io.errortracker.backend.domain.ErrorDocument;
import io.errortracker.backend.domain.Project;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

@Service
public class EmailService {

    private final JavaMailSender mailSender;
    private final TemplateEngine templateEngine;

    @Value("${spring.mail.username}")
    private String from;

    @Value("${app.base-url}")
    private String baseUrl;

    public EmailService(JavaMailSender mailSender, TemplateEngine templateEngine) {
        this.mailSender = mailSender;
        this.templateEngine = templateEngine;
    }

    public void sendNewErrorAlert(Project project, ErrorDocument error) {
        send(project, error, "new-error");
    }

    public void sendSpikeAlert(Project project, ErrorDocument error) {
        send(project, error, "spike");
    }

    private void send(Project project, ErrorDocument error, String alertType) {
        if (project.getAlertEmails().isEmpty()) return;
        try {
            Context ctx = new Context();
            ctx.setVariable("project", project);
            ctx.setVariable("error", error);
            ctx.setVariable("alertType", alertType);
            ctx.setVariable("errorUrl", baseUrl + "/errors/" + error.getId());

            String html = templateEngine.process("email/alert", ctx);
            String subject = alertType.equals("spike")
                ? "[Error Tracker] Spike detectado em " + project.getName()
                : "[Error Tracker] Novo erro em " + project.getName();

            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setFrom(from);
            helper.setTo(project.getAlertEmails().toArray(new String[0]));
            helper.setSubject(subject);
            helper.setText(html, true);
            mailSender.send(message);
        } catch (MessagingException e) {
            throw new RuntimeException("Failed to send alert email", e);
        }
    }
}

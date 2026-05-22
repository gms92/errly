package io.errly.backend.infrastructure.email;

import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.PlanLimits;
import io.errly.backend.domain.Project;
import io.errly.backend.domain.Subscription;
import io.errly.backend.domain.port.EmailNotificationPort;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

@Service
public class EmailService implements EmailNotificationPort {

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

    @Override
    public void sendPasswordResetEmail(String recipientEmail, String resetUrl) {
        try {
            Context ctx = new Context();
            ctx.setVariable("resetUrl", resetUrl);

            String html = templateEngine.process("email/password-reset", ctx);
            String subject = "Reset your Errly password";

            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setFrom(from);
            helper.setTo(recipientEmail);
            helper.setSubject(subject);
            helper.setText(html, true);
            mailSender.send(message);
        } catch (MessagingException e) {
            throw new RuntimeException("Failed to send password reset email", e);
        }
    }

    @Override
    public void sendNewErrorAlert(Project project, ErrorDocument error) {
        send(project, error, "new-error");
    }

    @Override
    public void sendSpikeAlert(Project project, ErrorDocument error) {
        send(project, error, "spike");
    }

    @Override
    public void sendWarningEmail(String recipientEmail, Subscription subscription) {
        try {
            Context ctx = new Context();
            ctx.setVariable("subscription", subscription);
            ctx.setVariable("errorCount", subscription.getErrorCountCurrentPeriod());
            ctx.setVariable("planLimit", PlanLimits.forPlan(subscription.getPlan()));
            ctx.setVariable("upgradeUrl", baseUrl + "/upgrade");

            String html = templateEngine.process("email/warning", ctx);
            String subject = "You've used 80% of your monthly error quota";

            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setFrom(from);
            helper.setTo(recipientEmail);
            helper.setSubject(subject);
            helper.setText(html, true);
            mailSender.send(message);
        } catch (MessagingException e) {
            throw new RuntimeException("Failed to send warning email", e);
        }
    }

    @Override
    public void sendLimitReachedEmail(String recipientEmail, Subscription subscription) {
        try {
            Context ctx = new Context();
            ctx.setVariable("subscription", subscription);
            ctx.setVariable("errorCount", subscription.getErrorCountCurrentPeriod());
            ctx.setVariable("upgradeUrl", baseUrl + "/upgrade");

            String html = templateEngine.process("email/limit-reached", ctx);
            String subject = "Monthly error limit reached — Errly is working";

            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setFrom(from);
            helper.setTo(recipientEmail);
            helper.setSubject(subject);
            helper.setText(html, true);
            mailSender.send(message);
        } catch (MessagingException e) {
            throw new RuntimeException("Failed to send limit-reached email", e);
        }
    }

    @Override
    public void sendResolvedReturnedAlert(Project project, ErrorDocument error) {
        if (!project.isAlertEmailsEnabled() || project.getAlertEmails().isEmpty()) return;
        try {
            Context ctx = new Context();
            ctx.setVariable("project", project);
            ctx.setVariable("error", error);
            ctx.setVariable("errorUrl", baseUrl + "/errors/" + error.getId());

            String html = templateEngine.process("email/resolved-returned", ctx);
            String subject = "[Errly] Resolved error returned in " + project.getName();

            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setFrom(from);
            helper.setTo(project.getAlertEmails().toArray(new String[0]));
            helper.setSubject(subject);
            helper.setText(html, true);
            mailSender.send(message);
        } catch (MessagingException e) {
            throw new RuntimeException("Failed to send resolved-returned email", e);
        }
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
                ? "[Error Tracker] Spike detected in " + project.getName()
                : "[Error Tracker] New error in " + project.getName();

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

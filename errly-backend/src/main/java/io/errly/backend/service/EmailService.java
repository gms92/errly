package io.errly.backend.service;

import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.Project;
import io.errly.backend.domain.Subscription;
import io.errly.backend.domain.User;
import io.errly.backend.repository.UserRepository;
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
    private final UserRepository userRepo;

    @Value("${spring.mail.username}")
    private String from;

    @Value("${app.base-url}")
    private String baseUrl;

    public EmailService(JavaMailSender mailSender, TemplateEngine templateEngine, UserRepository userRepo) {
        this.mailSender = mailSender;
        this.templateEngine = templateEngine;
        this.userRepo = userRepo;
    }

    public void sendNewErrorAlert(Project project, ErrorDocument error) {
        send(project, error, "new-error");
    }

    public void sendSpikeAlert(Project project, ErrorDocument error) {
        send(project, error, "spike");
    }

    public void sendWarningEmail(Subscription subscription) {
        User user = userRepo.findById(subscription.getUserId()).orElse(null);
        if (user == null) return;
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
            helper.setTo(user.getEmail());
            helper.setSubject(subject);
            helper.setText(html, true);
            mailSender.send(message);
        } catch (MessagingException e) {
            throw new RuntimeException("Failed to send warning email", e);
        }
    }

    public void sendLimitReachedEmail(Subscription subscription) {
        User user = userRepo.findById(subscription.getUserId()).orElse(null);
        if (user == null) return;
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
            helper.setTo(user.getEmail());
            helper.setSubject(subject);
            helper.setText(html, true);
            mailSender.send(message);
        } catch (MessagingException e) {
            throw new RuntimeException("Failed to send limit-reached email", e);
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

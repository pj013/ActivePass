package com.example.app.email;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.EnableAsync;

/**
 * Chooses how notification emails are delivered:
 * Brevo API when BREVO_API_KEY is set, otherwise SMTP when MAIL_HOST is set,
 * otherwise emails are only logged.
 */
@Configuration
@EnableAsync
public class EmailConfig {
    private static final Logger log = LoggerFactory.getLogger(EmailConfig.class);

    @Bean
    public EmailSender emailSender(
            @Value("${app.brevo.api-key:}") String brevoApiKey,
            @Value("${app.brevo.api-url:https://api.brevo.com/v3/smtp/email}") String brevoApiUrl,
            @Value("${app.brevo.sender-email:}") String brevoSenderEmail,
            @Value("${spring.mail.host:}") String smtpHost,
            @Value("${app.mail.from}") String fromEmail,
            @Value("${app.mail.from-name:ActivePass}") String fromName,
            ObjectProvider<JavaMailSender> mailSenders) {
        if (!brevoApiKey.isBlank()) {
            String sender = brevoSenderEmail.isBlank() ? fromEmail : brevoSenderEmail;
            log.info("Notification emails will be sent through the Brevo API as {}", sender);
            return new BrevoEmailSender(brevoApiUrl, brevoApiKey, sender, fromName);
        }
        JavaMailSender mailSender = mailSenders.getIfAvailable();
        if (!smtpHost.isBlank() && mailSender != null) {
            log.info("Emails will be sent through SMTP server {}", smtpHost);
            return new SmtpEmailSender(mailSender, fromEmail, fromName);
        }
        log.warn("No email provider configured (set BREVO_API_KEY or MAIL_HOST); notification emails will only be logged");
        return new LoggingEmailSender();
    }

    static class LoggingEmailSender implements EmailSender {
        @Override
        public void send(EmailMessage message) {
            log.info("Email not sent (no provider configured): to={} subject=\"{}\"",
                    message.toEmail(), message.subject());
        }

        @Override
        public boolean supportsInlineImages() {
            return true;
        }

        @Override
        public String name() {
            return "log only";
        }

        @Override
        public boolean isConfigured() {
            return false;
        }
    }
}

package com.example.app.email;

import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;

import org.springframework.core.io.ByteArrayResource;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;

/** Sends email through the SMTP server configured with spring.mail.* (MAIL_HOST etc.). */
public class SmtpEmailSender implements EmailSender {
    private final JavaMailSender mailSender;
    private final String fromEmail;
    private final String fromName;

    public SmtpEmailSender(JavaMailSender mailSender, String fromEmail, String fromName) {
        this.mailSender = mailSender;
        this.fromEmail = fromEmail;
        this.fromName = fromName;
    }

    @Override
    public void send(EmailMessage message) {
        try {
            MimeMessage mime = mailSender.createMimeMessage();
            boolean multipart = message.htmlBody() != null || !message.attachments().isEmpty();
            MimeMessageHelper helper = new MimeMessageHelper(mime, multipart, StandardCharsets.UTF_8.name());
            helper.setFrom(new InternetAddress(fromEmail, fromName, StandardCharsets.UTF_8.name()));
            helper.setTo(message.toName() == null || message.toName().isBlank()
                    ? new InternetAddress(message.toEmail())
                    : new InternetAddress(message.toEmail(), message.toName(), StandardCharsets.UTF_8.name()));
            helper.setSubject(message.subject());
            if (message.htmlBody() != null) {
                helper.setText(message.textBody() == null ? "" : message.textBody(), message.htmlBody());
            } else {
                helper.setText(message.textBody() == null ? "" : message.textBody());
            }
            for (EmailMessage.Attachment file : message.attachments()) {
                ByteArrayResource resource = new ByteArrayResource(file.content());
                if (file.inline()) {
                    helper.addInline(file.contentId(), resource, file.contentType());
                } else {
                    helper.addAttachment(file.fileName(), resource, file.contentType());
                }
            }
            mailSender.send(mime);
        } catch (MessagingException | UnsupportedEncodingException e) {
            throw new EmailDeliveryException("Could not build the email message", e);
        }
    }

    @Override
    public boolean supportsInlineImages() {
        return true;
    }

    @Override
    public String name() {
        return "SMTP";
    }
}

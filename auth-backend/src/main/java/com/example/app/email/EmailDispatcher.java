package com.example.app.email;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Delivers queued emails only after the database transaction that produced them commits,
 * on a background thread, so a slow or failing mail provider never breaks the user's request.
 */
@Component
public class EmailDispatcher {
    private static final Logger log = LoggerFactory.getLogger(EmailDispatcher.class);

    private final EmailSender sender;

    public EmailDispatcher(EmailSender sender) {
        this.sender = sender;
    }

    public record EmailsRequested(List<EmailMessage> messages) {}

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onEmailsRequested(EmailsRequested request) {
        for (EmailMessage message : request.messages()) {
            try {
                sender.send(message);
                log.info("Sent \"{}\" to {} via {}", message.subject(), message.toEmail(), sender.name());
            } catch (RuntimeException e) {
                log.error("Failed to send \"{}\" to {} via {}: {}",
                        message.subject(), message.toEmail(), sender.name(), e.getMessage(), e);
            }
        }
    }
}

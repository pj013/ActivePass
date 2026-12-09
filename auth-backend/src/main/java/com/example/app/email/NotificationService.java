package com.example.app.email;

import java.util.List;
import java.util.function.Supplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import com.example.app.model.Event;
import com.example.app.model.EventRegistration;

/**
 * Entry point for email notifications. Call it inside the business transaction: the email is
 * built immediately (while lazy entities are loadable) and sent by {@link EmailDispatcher}
 * once the transaction commits. If the transaction rolls back, nothing is sent.
 */
@Service
public class NotificationService {
    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final EmailTemplates templates;
    private final EmailSender sender;
    private final ApplicationEventPublisher publisher;

    public NotificationService(EmailTemplates templates, EmailSender sender, ApplicationEventPublisher publisher) {
        this.templates = templates;
        this.sender = sender;
        this.publisher = publisher;
    }

    public void ticketIssued(EventRegistration registration) {
        queue(() -> List.of(templates.ticket(registration, sender.supportsInlineImages())));
    }

    public void registrationCancelled(EventRegistration registration) {
        queue(() -> List.of(templates.registrationCancelled(registration)));
    }

    public void eventDecided(Event event) {
        queue(() -> List.of(templates.eventDecision(event)));
    }

    public void eventUpdated(List<EventRegistration> registrations) {
        queue(() -> registrations.stream().map(templates::eventUpdated).toList());
    }

    public void eventCancelled(List<EventRegistration> registrations) {
        queue(() -> registrations.stream().map(templates::eventCancelled).toList());
    }

    private void queue(Supplier<List<EmailMessage>> builder) {
        try {
            List<EmailMessage> messages = builder.get();
            if (!messages.isEmpty()) publisher.publishEvent(new EmailDispatcher.EmailsRequested(messages));
        } catch (RuntimeException e) {
            // A notification problem must never undo the user's registration or event change.
            log.error("Could not prepare notification email: {}", e.getMessage(), e);
        }
    }
}

package com.example.app.email;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import com.example.app.model.Event;

class EmailDispatcherTest {
    @Test
    void oneFailedEmailDoesNotStopTheRest() {
        EmailSender sender = mock(EmailSender.class);
        EmailMessage first = new EmailMessage("a@example.com", null, "A", "A", null, List.of());
        EmailMessage second = new EmailMessage("b@example.com", null, "B", "B", null, List.of());
        doThrow(new EmailDeliveryException("down", null)).when(sender).send(first);

        new EmailDispatcher(sender).onEmailsRequested(new EmailDispatcher.EmailsRequested(List.of(first, second)));

        verify(sender).send(second);
    }

    @Test
    void notificationsAreQueuedForAfterCommitAndEmptyBatchesAreSkipped() {
        EmailTemplates templates = mock(EmailTemplates.class);
        ApplicationEventPublisher publisher = mock(ApplicationEventPublisher.class);
        NotificationService notifications =
                new NotificationService(templates, mock(EmailSender.class), publisher);
        Event event = mock(Event.class);
        EmailMessage message = new EmailMessage("o@example.com", null, "Approved", "ok", null, List.of());
        when(templates.eventDecision(event)).thenReturn(message);

        notifications.eventUpdated(List.of());
        notifications.eventDecided(event);

        verify(publisher, times(1)).publishEvent(any(Object.class));
        verify(publisher).publishEvent(new EmailDispatcher.EmailsRequested(List.of(message)));
    }

    @Test
    void templateFailuresAreLoggedInsteadOfBreakingTheRequest() {
        EmailTemplates templates = mock(EmailTemplates.class);
        ApplicationEventPublisher publisher = mock(ApplicationEventPublisher.class);
        Event event = mock(Event.class);
        when(templates.eventDecision(event)).thenThrow(new IllegalStateException("boom"));

        new NotificationService(templates, mock(EmailSender.class), publisher).eventDecided(event);

        verify(publisher, never()).publishEvent(any(Object.class));
    }
}

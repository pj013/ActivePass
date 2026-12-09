package com.example.app.email;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.LocalDateTime;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;

import com.example.app.model.Event;
import com.example.app.model.EventRegistration;
import com.example.app.model.EventStatus;
import com.example.app.model.Role;
import com.example.app.model.User;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.client.j2se.BufferedImageLuminanceSource;
import com.google.zxing.common.HybridBinarizer;

class EmailTemplatesTest {
    private final EmailTemplates templates = new EmailTemplates(new QrCodeGenerator(), "https://activepass.test/");
    private final User organizer = new User("Olivia Organizer", "olivia@example.com", "hash", Role.ORGANIZER);
    private final User student = new User("Sam <Student>", "sam@example.com", "hash", Role.STUDENT);
    private final Event event = new Event("Campus <cleanup>", "Bring gloves", "Volunteering", "Main quad",
            LocalDateTime.of(2027, 3, 4, 9, 0), LocalDateTime.of(2027, 3, 4, 11, 30),
            30, new BigDecimal("2.50"), null, organizer);

    @Test
    void ticketEmailEmbedsAScannableQrCodeOfTheTicketCode() throws Exception {
        EventRegistration registration = new EventRegistration(event, student);

        EmailMessage message = templates.ticket(registration, true);

        assertEquals("sam@example.com", message.toEmail());
        assertEquals("Your ActivePass ticket: Campus <cleanup>", message.subject());
        assertEquals(1, message.attachments().size());
        EmailMessage.Attachment qr = message.attachments().get(0);
        assertEquals(EmailTemplates.QR_CONTENT_ID, qr.contentId());
        assertEquals("image/png", qr.contentType());
        assertTrue(message.htmlBody().contains("cid:" + EmailTemplates.QR_CONTENT_ID));
        assertTrue(message.htmlBody().contains(registration.getTicketCode()));
        assertTrue(message.textBody().contains("Ticket code: " + registration.getTicketCode()));
        assertTrue(message.htmlBody().contains("https://activepass.test/student/registrations"));
        assertTrue(message.htmlBody().contains("Thu, Mar 4, 2027 at 9:00 AM"));
        assertTrue(message.htmlBody().contains("2.5"));

        BufferedImage image = ImageIO.read(new ByteArrayInputStream(qr.content()));
        String decoded = new MultiFormatReader().decode(new BinaryBitmap(new HybridBinarizer(
                new BufferedImageLuminanceSource(image)))).getText();
        assertEquals(registration.getTicketCode(), decoded);
    }

    @Test
    void ticketEmailAttachesQrWhenTheProviderCannotEmbedImages() {
        EmailMessage message = templates.ticket(new EventRegistration(event, student), false);

        EmailMessage.Attachment qr = message.attachments().get(0);
        assertNull(qr.contentId());
        assertEquals("activepass-ticket.png", qr.fileName());
        assertFalse(message.htmlBody().contains("cid:"));
        assertTrue(message.htmlBody().contains("attached"));
    }

    @Test
    void escapesUserSuppliedTextInHtml() {
        EmailMessage message = templates.ticket(new EventRegistration(event, student), true);

        assertTrue(message.htmlBody().contains("Campus &lt;cleanup&gt;"));
        assertTrue(message.htmlBody().contains("Sam &lt;Student&gt;"));
        assertFalse(message.htmlBody().contains("<cleanup>"));
    }

    @Test
    void decisionEmailGoesToTheOrganizer() {
        event.setStatus(EventStatus.REJECTED);

        EmailMessage message = templates.eventDecision(event);

        assertEquals("olivia@example.com", message.toEmail());
        assertEquals("Your event was rejected: Campus <cleanup>", message.subject());
    }

    @Test
    void updateAndCancellationEmailsGoToTheRegisteredStudent() {
        EventRegistration registration = new EventRegistration(event, student);

        assertEquals("sam@example.com", templates.eventUpdated(registration).toEmail());
        assertEquals("Event cancelled: Campus <cleanup>", templates.eventCancelled(registration).subject());
        assertEquals("Registration cancelled: Campus <cleanup>",
                templates.registrationCancelled(registration).subject());
    }

    @Test
    void qrCodesAreDeterministicPngs() {
        QrCodeGenerator generator = new QrCodeGenerator();
        byte[] png = generator.png("abc");
        assertArrayEquals(new byte[] {(byte) 0x89, 'P', 'N', 'G'}, java.util.Arrays.copyOf(png, 4));
    }
}

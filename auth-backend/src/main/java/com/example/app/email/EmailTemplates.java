package com.example.app.email;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

import com.example.app.model.Event;
import com.example.app.model.EventRegistration;
import com.example.app.model.EventStatus;
import com.example.app.model.User;

/** Builds the HTML + plain-text bodies of every ActivePass notification email. */
@Component
public class EmailTemplates {
    static final String QR_CONTENT_ID = "ticket-qr";
    private static final DateTimeFormatter DATE_TIME =
            DateTimeFormatter.ofPattern("EEE, MMM d, yyyy 'at' h:mm a", Locale.ENGLISH);

    private final QrCodeGenerator qrCodes;
    private final String frontendUrl;

    public EmailTemplates(QrCodeGenerator qrCodes, @Value("${app.frontend-url}") String frontendUrl) {
        this.qrCodes = qrCodes;
        this.frontendUrl = frontendUrl.replaceAll("/+$", "");
    }

    public EmailMessage ticket(EventRegistration registration, boolean inlineImages) {
        Event event = registration.getEvent();
        User student = registration.getStudent();
        String code = registration.getTicketCode();
        String link = frontendUrl + "/student/registrations";

        String qrHtml = inlineImages
                ? "<p style=\"text-align:center;margin:24px 0 8px\"><img src=\"cid:" + QR_CONTENT_ID
                        + "\" width=\"220\" height=\"220\" alt=\"Ticket QR code\"></p>"
                : "<p style=\"text-align:center;margin:24px 0 8px\"><strong>Your QR ticket is attached"
                        + " to this email (activepass-ticket.png).</strong></p>";
        String html = layout("You're registered!",
                "<p>Hi " + esc(student.getFullName()) + ",</p>"
                + "<p>You are registered for <strong>" + esc(event.getTitle()) + "</strong>."
                + " Show this QR code to the organizer at the event to check in.</p>"
                + eventDetailsHtml(event)
                + qrHtml
                + "<p style=\"text-align:center;margin:0 0 24px;color:#555\">Ticket code<br>"
                + "<code style=\"font-size:14px\">" + esc(code) + "</code></p>"
                + button(link, "View my registrations"));
        String text = "Hi " + student.getFullName() + ",\n\n"
                + "You are registered for " + event.getTitle() + ".\n\n"
                + eventDetailsText(event)
                + "\nShow the attached QR code at the event to check in.\n"
                + "Ticket code: " + code + "\n\n"
                + "View your registrations: " + link + "\n";

        List<EmailMessage.Attachment> files = new ArrayList<>();
        files.add(new EmailMessage.Attachment(inlineImages ? QR_CONTENT_ID : null,
                "activepass-ticket.png", "image/png", qrCodes.png(code)));
        return new EmailMessage(student.getEmail(), student.getFullName(),
                "Your ActivePass ticket: " + event.getTitle(), text, html, files);
    }

    public EmailMessage passwordReset(User user, String resetUrl, long expiresInMinutes) {
        String html = layout("Reset your password",
                "<p>Hi " + esc(user.getFullName()) + ",</p>"
                + "<p>We received a request to reset your ActivePass password. Use the button below to choose"
                + " a new one. The link expires in " + expiresInMinutes + " minutes and can only be used once.</p>"
                + button(resetUrl, "Reset password")
                + "<p style=\"color:#555;font-size:13px\">If the button does not work, copy this link into your"
                + " browser:<br><span style=\"word-break:break-all\">" + esc(resetUrl) + "</span></p>"
                + "<p style=\"color:#555;font-size:13px\">If you did not request this, you can ignore this email;"
                + " your password will not change.</p>");
        String text = "Hi " + user.getFullName() + ",\n\n"
                + "Use this link to reset your ActivePass password. It expires in " + expiresInMinutes
                + " minutes and can only be used once:\n\n" + resetUrl
                + "\n\nIf you did not request this, you can ignore this email.\n";
        return new EmailMessage(user.getEmail(), user.getFullName(),
                "Reset your ActivePass password", text, html, List.of());
    }

    public EmailMessage registrationCancelled(EventRegistration registration) {
        Event event = registration.getEvent();
        User student = registration.getStudent();
        String html = layout("Registration cancelled",
                "<p>Hi " + esc(student.getFullName()) + ",</p>"
                + "<p>Your registration for <strong>" + esc(event.getTitle()) + "</strong> was cancelled."
                + " Your ticket for this event is no longer valid.</p>"
                + eventDetailsHtml(event)
                + button(frontendUrl + "/events", "Browse events"));
        String text = "Hi " + student.getFullName() + ",\n\n"
                + "Your registration for " + event.getTitle() + " was cancelled."
                + " Your ticket for this event is no longer valid.\n\n"
                + eventDetailsText(event);
        return new EmailMessage(student.getEmail(), student.getFullName(),
                "Registration cancelled: " + event.getTitle(), text, html, List.of());
    }

    public EmailMessage eventDecision(Event event) {
        User organizer = event.getOrganizer();
        boolean approved = event.getStatus() == EventStatus.APPROVED;
        String verdict = approved ? "approved" : "rejected";
        String detail = approved
                ? "It is now visible to students and open for registration."
                : "It will not be published. You can review the details and submit a new event.";
        String html = layout("Event " + verdict,
                "<p>Hi " + esc(organizer.getFullName()) + ",</p>"
                + "<p>Your event <strong>" + esc(event.getTitle()) + "</strong> was " + verdict
                + " by an administrator. " + detail + "</p>"
                + eventDetailsHtml(event)
                + button(frontendUrl + "/organizer/events", "Manage my events"));
        String text = "Hi " + organizer.getFullName() + ",\n\n"
                + "Your event " + event.getTitle() + " was " + verdict + " by an administrator. "
                + detail + "\n\n" + eventDetailsText(event);
        return new EmailMessage(organizer.getEmail(), organizer.getFullName(),
                "Your event was " + verdict + ": " + event.getTitle(), text, html, List.of());
    }

    public EmailMessage eventUpdated(EventRegistration registration) {
        Event event = registration.getEvent();
        User student = registration.getStudent();
        String html = layout("Event details changed",
                "<p>Hi " + esc(student.getFullName()) + ",</p>"
                + "<p>The organizer updated <strong>" + esc(event.getTitle()) + "</strong>,"
                + " an event you are registered for. Here are the latest details:</p>"
                + eventDetailsHtml(event)
                + "<p>Your existing ticket is still valid.</p>"
                + button(frontendUrl + "/student/registrations", "View my registrations"));
        String text = "Hi " + student.getFullName() + ",\n\n"
                + "The organizer updated " + event.getTitle()
                + ", an event you are registered for. Latest details:\n\n"
                + eventDetailsText(event) + "\nYour existing ticket is still valid.\n";
        return new EmailMessage(student.getEmail(), student.getFullName(),
                "Event updated: " + event.getTitle(), text, html, List.of());
    }

    public EmailMessage eventCancelled(EventRegistration registration) {
        Event event = registration.getEvent();
        User student = registration.getStudent();
        String html = layout("Event cancelled",
                "<p>Hi " + esc(student.getFullName()) + ",</p>"
                + "<p>Unfortunately, <strong>" + esc(event.getTitle()) + "</strong> has been cancelled."
                + " Your registration and ticket have been withdrawn.</p>"
                + eventDetailsHtml(event)
                + button(frontendUrl + "/events", "Find another event"));
        String text = "Hi " + student.getFullName() + ",\n\n"
                + "Unfortunately, " + event.getTitle() + " has been cancelled."
                + " Your registration and ticket have been withdrawn.\n\n"
                + eventDetailsText(event);
        return new EmailMessage(student.getEmail(), student.getFullName(),
                "Event cancelled: " + event.getTitle(), text, html, List.of());
    }

    private static String eventDetailsHtml(Event event) {
        return "<table role=\"presentation\" style=\"width:100%;border-collapse:collapse;margin:16px 0;"
                + "background:#f6f7fb;border-radius:8px\">"
                + row("Event", event.getTitle())
                + row("Starts", format(event.getStartAt()))
                + row("Ends", format(event.getEndAt()))
                + row("Location", event.getLocation())
                + row("Organizer", event.getOrganizer().getFullName())
                + row("Activity credits", credits(event.getActivityCredits()))
                + "</table>";
    }

    private static String eventDetailsText(Event event) {
        return "Event: " + event.getTitle() + "\n"
                + "Starts: " + format(event.getStartAt()) + "\n"
                + "Ends: " + format(event.getEndAt()) + "\n"
                + "Location: " + event.getLocation() + "\n"
                + "Organizer: " + event.getOrganizer().getFullName() + "\n"
                + "Activity credits: " + credits(event.getActivityCredits()) + "\n";
    }

    private static String row(String label, String value) {
        return "<tr><td style=\"padding:8px 12px;color:#555;width:140px\">" + esc(label) + "</td>"
                + "<td style=\"padding:8px 12px;font-weight:600\">" + esc(value) + "</td></tr>";
    }

    private static String button(String url, String label) {
        return "<p style=\"text-align:center;margin:24px 0\"><a href=\"" + esc(url) + "\" style=\"background:#2952cc;"
                + "color:#fff;text-decoration:none;padding:12px 20px;border-radius:6px;display:inline-block\">"
                + esc(label) + "</a></p>";
    }

    private static String layout(String heading, String content) {
        return "<!DOCTYPE html><html><body style=\"margin:0;background:#eef0f5;font-family:Arial,Helvetica,"
                + "sans-serif;color:#1d1f24\"><div style=\"max-width:560px;margin:0 auto;padding:24px\">"
                + "<div style=\"background:#fff;border-radius:10px;padding:28px\">"
                + "<p style=\"margin:0 0 4px;color:#2952cc;font-weight:700;letter-spacing:.5px\">ActivePass</p>"
                + "<h1 style=\"margin:0 0 16px;font-size:22px\">" + esc(heading) + "</h1>"
                + content
                + "</div><p style=\"color:#777;font-size:12px;text-align:center\">"
                + "You received this email because you have an ActivePass account.</p></div></body></html>";
    }

    private static String format(LocalDateTime value) {
        return value == null ? "" : DATE_TIME.format(value);
    }

    private static String credits(BigDecimal value) {
        return value == null ? "0" : value.stripTrailingZeros().toPlainString();
    }

    private static String esc(String value) {
        return value == null ? "" : HtmlUtils.htmlEscape(value);
    }
}

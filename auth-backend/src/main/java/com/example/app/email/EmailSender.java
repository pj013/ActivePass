package com.example.app.email;

/** One way of delivering an {@link EmailMessage} (Brevo API, SMTP, ...). */
public interface EmailSender {
    void send(EmailMessage message);

    /** Whether {@code cid:} images in the HTML body are shown inline by this sender. */
    boolean supportsInlineImages();

    String name();

    /** False when no real provider is configured and messages are only logged. */
    default boolean isConfigured() {
        return true;
    }
}

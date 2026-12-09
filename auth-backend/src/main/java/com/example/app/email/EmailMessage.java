package com.example.app.email;

import java.util.List;

/**
 * A provider-neutral email. Inline images are referenced from the HTML body as
 * {@code <img src="cid:CONTENT_ID">}; senders that cannot embed them send them as attachments.
 */
public record EmailMessage(
        String toEmail,
        String toName,
        String subject,
        String textBody,
        String htmlBody,
        List<Attachment> attachments) {

    public EmailMessage {
        attachments = attachments == null ? List.of() : List.copyOf(attachments);
    }

    public record Attachment(String contentId, String fileName, String contentType, byte[] content) {
        public boolean inline() {
            return contentId != null;
        }
    }
}

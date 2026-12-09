package com.example.app.email;

import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/**
 * Sends transactional email through the Brevo HTTP API (POST /v3/smtp/email).
 * The sender address must be a verified sender in the Brevo account.
 */
public class BrevoEmailSender implements EmailSender {
    private final RestClient client;
    private final String senderEmail;
    private final String senderName;

    public BrevoEmailSender(String apiUrl, String apiKey, String senderEmail, String senderName) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(10_000);
        requestFactory.setReadTimeout(20_000);
        this.client = RestClient.builder()
                .baseUrl(apiUrl)
                .requestFactory(requestFactory)
                .defaultHeader("api-key", apiKey)
                .defaultHeader("accept", MediaType.APPLICATION_JSON_VALUE)
                .build();
        this.senderEmail = senderEmail;
        this.senderName = senderName;
    }

    BrevoEmailSender(RestClient client, String senderEmail, String senderName) {
        this.client = client;
        this.senderEmail = senderEmail;
        this.senderName = senderName;
    }

    @Override
    public void send(EmailMessage message) {
        try {
            client.post()
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload(message))
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientResponseException e) {
            throw new EmailDeliveryException("Brevo rejected the email (HTTP " + e.getStatusCode().value()
                    + "): " + e.getResponseBodyAsString(), e);
        }
    }

    Map<String, Object> payload(EmailMessage message) {
        Map<String, Object> to = new LinkedHashMap<>();
        to.put("email", message.toEmail());
        if (message.toName() != null && !message.toName().isBlank()) to.put("name", message.toName());

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("sender", Map.of("email", senderEmail, "name", senderName));
        body.put("to", List.of(to));
        body.put("subject", message.subject());
        if (message.htmlBody() != null) body.put("htmlContent", message.htmlBody());
        if (message.textBody() != null) body.put("textContent", message.textBody());
        if (!message.attachments().isEmpty()) {
            body.put("attachment", message.attachments().stream()
                    .map(file -> Map.of(
                            "name", file.fileName(),
                            "content", Base64.getEncoder().encodeToString(file.content())))
                    .toList());
        }
        return body;
    }

    @Override
    public boolean supportsInlineImages() {
        return false;
    }

    @Override
    public String name() {
        return "Brevo API";
    }
}

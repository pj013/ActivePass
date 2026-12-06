package com.example.app.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class GoogleCalendarProperties {
    private final String clientId;
    private final String clientSecret;
    private final String redirectUri;
    private final String tokenEncryptionKey;
    private final String timeZone;

    public GoogleCalendarProperties(
            @Value("${app.google-calendar.client-id:}") String clientId,
            @Value("${app.google-calendar.client-secret:}") String clientSecret,
            @Value("${app.google-calendar.redirect-uri:}") String redirectUri,
            @Value("${app.google-calendar.token-encryption-key:}") String tokenEncryptionKey,
            @Value("${app.google-calendar.time-zone:Asia/Manila}") String timeZone) {
        this.clientId = clientId;
        this.clientSecret = clientSecret;
        this.redirectUri = redirectUri;
        this.tokenEncryptionKey = tokenEncryptionKey;
        this.timeZone = timeZone;
    }

    public String getClientId() { return clientId; }
    public String getClientSecret() { return clientSecret; }
    public String getRedirectUri() { return redirectUri; }
    public String getTokenEncryptionKey() { return tokenEncryptionKey; }
    public String getTimeZone() { return timeZone; }

    public boolean hasOAuthCredentials() {
        return hasText(clientId) && hasText(clientSecret) && hasText(redirectUri);
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}

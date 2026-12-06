package com.example.app.service;

import com.example.app.dto.CalendarConnectionStatus;
import com.example.app.model.GoogleCalendarConnection;
import com.example.app.model.GoogleOAuthState;
import com.example.app.model.User;
import com.example.app.repository.GoogleCalendarConnectionRepository;
import com.example.app.repository.GoogleOAuthStateRepository;
import com.example.app.repository.UserRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.DateTimeException;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Base64;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.UriComponentsBuilder;

@Service
public class GoogleCalendarConnectionService {
    private static final String AUTHORIZATION_ENDPOINT = "https://accounts.google.com/o/oauth2/v2/auth";
    private static final String CALENDAR_SCOPE = "https://www.googleapis.com/auth/calendar.events";

    private final GoogleCalendarProperties properties;
    private final GoogleTokenCipher tokenCipher;
    private final GoogleCalendarClient googleClient;
    private final GoogleCalendarConnectionRepository connections;
    private final GoogleOAuthStateRepository states;
    private final UserRepository users;
    private final CalendarSyncJobService syncJobs;
    private final SecureRandom secureRandom = new SecureRandom();

    public GoogleCalendarConnectionService(
            GoogleCalendarProperties properties,
            GoogleTokenCipher tokenCipher,
            GoogleCalendarClient googleClient,
            GoogleCalendarConnectionRepository connections,
            GoogleOAuthStateRepository states,
            UserRepository users,
            CalendarSyncJobService syncJobs) {
        this.properties = properties;
        this.tokenCipher = tokenCipher;
        this.googleClient = googleClient;
        this.connections = connections;
        this.states = states;
        this.users = users;
        this.syncJobs = syncJobs;
    }

    public CalendarConnectionStatus status(String email) {
        User user = user(email);
        return new CalendarConnectionStatus(isConfigured(), connections.findByUser_Id(user.getId()).isPresent());
    }

    public boolean isConfigured() {
        if (!properties.hasOAuthCredentials() || !tokenCipher.isConfigured()) {
            return false;
        }
        try {
            ZoneId.of(properties.getTimeZone());
            return true;
        } catch (DateTimeException ex) {
            return false;
        }
    }

    @Transactional
    public String authorizationUrl(String email) {
        requireConfiguration();
        User user = user(email);
        states.deleteByExpiresAtBefore(LocalDateTime.now());
        byte[] randomState = new byte[32];
        secureRandom.nextBytes(randomState);
        String state = Base64.getUrlEncoder().withoutPadding().encodeToString(randomState);
        states.save(new GoogleOAuthState(hashState(state), user, LocalDateTime.now().plusMinutes(10)));

        return UriComponentsBuilder.fromUriString(AUTHORIZATION_ENDPOINT)
                .queryParam("client_id", properties.getClientId())
                .queryParam("redirect_uri", properties.getRedirectUri())
                .queryParam("response_type", "code")
                .queryParam("scope", CALENDAR_SCOPE)
                .queryParam("access_type", "offline")
                .queryParam("prompt", "consent")
                .queryParam("include_granted_scopes", "true")
                .queryParam("state", state)
                .build()
                .encode()
                .toUriString();
    }

    @Transactional
    public GoogleOAuthUser consumeState(String state) {
        if (state == null || state.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Calendar authorization state is missing");
        }
        GoogleOAuthState savedState = states.findByStateHash(hashState(state))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Calendar authorization has expired; please connect again"));
        states.delete(savedState);
        if (!savedState.getExpiresAt().isAfter(LocalDateTime.now())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Calendar authorization has expired; please connect again");
        }
        return new GoogleOAuthUser(savedState.getUser().getId(), savedState.getUser().getEmail());
    }

    @Transactional
    public void completeAuthorization(GoogleOAuthUser oauthUser, String authorizationCode) {
        if (authorizationCode == null || authorizationCode.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Google did not return an authorization code");
        }
        requireConfiguration();
        GoogleCalendarClient.OAuthTokens tokens = googleClient.exchangeAuthorizationCode(
                authorizationCode, properties.getClientId(), properties.getClientSecret(),
                properties.getRedirectUri());

        User user = users.findById(oauthUser.userId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        GoogleCalendarConnection connection = connections.findByUser_Id(user.getId())
                .orElseGet(() -> new GoogleCalendarConnection(user, ""));
        String refreshToken = tokens.refreshToken();
        if (refreshToken == null || refreshToken.isBlank()) {
            if (connection.getEncryptedRefreshToken().isBlank()) {
                throw new GoogleCalendarException("Google did not provide a refresh token; please reconnect");
            }
        } else {
            connection.updateRefreshToken(tokenCipher.encrypt(refreshToken));
        }
        connections.save(connection);
        syncJobs.requeueWaitingForUser(user.getId());
    }

    @Transactional
    public void discardState(String state) {
        if (state == null || state.isBlank()) return;
        states.findByStateHash(hashState(state)).ifPresent(states::delete);
    }

    public java.util.Optional<String> refreshAccessToken(Long userId) {
        GoogleCalendarConnection connection = connections.findByUser_Id(userId).orElse(null);
        if (connection == null) return java.util.Optional.empty();
        String refreshToken = tokenCipher.decrypt(connection.getEncryptedRefreshToken());
        return java.util.Optional.of(googleClient.refreshAccessToken(
                refreshToken, properties.getClientId(), properties.getClientSecret()));
    }

    public String getTimeZone() {
        return properties.getTimeZone();
    }

    private void requireConfiguration() {
        if (!isConfigured()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Google Calendar is not configured. Set the Google OAuth and token encryption environment variables.");
        }
    }

    private User user(String email) {
        return users.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
    }

    private static String hashState(String state) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(state.getBytes(StandardCharsets.UTF_8));
            return java.util.HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable", ex);
        }
    }
}

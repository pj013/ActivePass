package com.example.app.service;

import com.fasterxml.jackson.databind.JsonNode;
import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.util.UriComponentsBuilder;

@Component
public class GoogleCalendarClient {
    private static final String TOKEN_ENDPOINT = "https://oauth2.googleapis.com/token";
    private static final String EVENTS_ENDPOINT =
            "https://www.googleapis.com/calendar/v3/calendars/primary/events";

    private final RestClient restClient;

    public GoogleCalendarClient() {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofSeconds(15));
        this.restClient = RestClient.builder().requestFactory(requestFactory).build();
    }

    public OAuthTokens exchangeAuthorizationCode(
            String code, String clientId, String clientSecret, String redirectUri) {
        LinkedMultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("code", code);
        form.add("client_id", clientId);
        form.add("client_secret", clientSecret);
        form.add("redirect_uri", redirectUri);
        form.add("grant_type", "authorization_code");
        return requestTokens(form);
    }

    public String refreshAccessToken(String refreshToken, String clientId, String clientSecret) {
        LinkedMultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("refresh_token", refreshToken);
        form.add("client_id", clientId);
        form.add("client_secret", clientSecret);
        form.add("grant_type", "refresh_token");
        return requestTokens(form).accessToken();
    }

    public String createEvent(String accessToken, CalendarSyncTask task) {
        String calendarEventId = GoogleCalendarEventIds.forRegistration(task.registrationId());
        try {
            JsonNode response = restClient.post()
                    .uri(UriComponentsBuilder.fromUriString(EVENTS_ENDPOINT)
                            .queryParam("sendUpdates", "all").build().toUri())
                    .contentType(MediaType.APPLICATION_JSON)
                    .headers(headers -> headers.setBearerAuth(accessToken))
                    .body(eventPayload(task, true))
                    .retrieve()
                    .body(JsonNode.class);
            if (response == null || !response.hasNonNull("id")) {
                throw new GoogleCalendarException("Google Calendar did not return an event identifier");
            }
            return response.get("id").asText();
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == 409 && eventExists(accessToken, calendarEventId)) {
                return calendarEventId;
            }
            throw new GoogleCalendarException(
                    "Google Calendar event creation failed (HTTP " + ex.getStatusCode().value() + ")", ex);
        } catch (ResourceAccessException ex) {
            throw new GoogleCalendarException("Google Calendar is unavailable", ex);
        }
    }

    public String updateEvent(String accessToken, CalendarSyncTask task) {
        String calendarEventId = GoogleCalendarEventIds.forRegistration(task.registrationId());
        URI uri = UriComponentsBuilder.fromUriString(EVENTS_ENDPOINT)
                .pathSegment(calendarEventId)
                .queryParam("sendUpdates", "all")
                .build()
                .encode()
                .toUri();
        try {
            restClient.patch()
                    .uri(uri)
                    .contentType(MediaType.APPLICATION_JSON)
                    .headers(headers -> headers.setBearerAuth(accessToken))
                    .body(eventPayload(task, false))
                    .retrieve()
                    .toBodilessEntity();
            return calendarEventId;
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == 404 || ex.getStatusCode().value() == 410) {
                return createEvent(accessToken, task);
            }
            throw new GoogleCalendarException(
                    "Google Calendar event update failed (HTTP " + ex.getStatusCode().value() + ")", ex);
        } catch (ResourceAccessException ex) {
            throw new GoogleCalendarException("Google Calendar is unavailable", ex);
        }
    }

    private boolean eventExists(String accessToken, String calendarEventId) {
        URI uri = UriComponentsBuilder.fromUriString(EVENTS_ENDPOINT)
                .pathSegment(calendarEventId)
                .build()
                .encode()
                .toUri();
        try {
            JsonNode response = restClient.get()
                    .uri(uri)
                    .headers(headers -> headers.setBearerAuth(accessToken))
                    .retrieve()
                    .body(JsonNode.class);
            return response != null && response.hasNonNull("id");
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == 404 || ex.getStatusCode().value() == 410) {
                return false;
            }
            throw new GoogleCalendarException(
                    "Google Calendar event lookup failed (HTTP " + ex.getStatusCode().value() + ")", ex);
        } catch (ResourceAccessException ex) {
            throw new GoogleCalendarException("Google Calendar is unavailable", ex);
        }
    }

    public void deleteEvent(String accessToken, String calendarEventId) {
        URI uri = UriComponentsBuilder.fromUriString(EVENTS_ENDPOINT)
                .pathSegment(calendarEventId)
                .queryParam("sendUpdates", "all")
                .build()
                .encode()
                .toUri();
        try {
            restClient.delete()
                    .uri(uri)
                    .headers(headers -> headers.setBearerAuth(accessToken))
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == 404 || ex.getStatusCode().value() == 410) {
                return;
            }
            throw new GoogleCalendarException(
                    "Google Calendar event deletion failed (HTTP " + ex.getStatusCode().value() + ")", ex);
        } catch (ResourceAccessException ex) {
            throw new GoogleCalendarException("Google Calendar is unavailable", ex);
        }
    }

    private OAuthTokens requestTokens(LinkedMultiValueMap<String, String> form) {
        try {
            JsonNode response = restClient.post()
                    .uri(TOKEN_ENDPOINT)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(JsonNode.class);
            if (response == null || !response.hasNonNull("access_token")) {
                throw new GoogleCalendarException("Google did not return an access token");
            }
            String refreshToken = response.hasNonNull("refresh_token")
                    ? response.get("refresh_token").asText()
                    : null;
            return new OAuthTokens(response.get("access_token").asText(), refreshToken);
        } catch (RestClientResponseException ex) {
            throw new GoogleCalendarException(
                    "Google Calendar authorization failed (HTTP " + ex.getStatusCode().value() + ")", ex);
        } catch (ResourceAccessException ex) {
            throw new GoogleCalendarException("Google authorization service is unavailable", ex);
        }
    }

    private static Map<String, Object> eventPayload(CalendarSyncTask task, boolean includeId) {
        Map<String, Object> payload = new LinkedHashMap<>();
        if (includeId) {
            payload.put("id", GoogleCalendarEventIds.forRegistration(task.registrationId()));
        }
        payload.put("summary", task.eventTitle());
        payload.put("description", task.eventDescription());
        payload.put("location", task.eventLocation());
        payload.put("start", Map.of(
                "dateTime", task.eventStartAt().atZone(ZoneId.of(task.timeZone()))
                        .format(DateTimeFormatter.ISO_OFFSET_DATE_TIME),
                "timeZone", task.timeZone()));
        payload.put("end", Map.of(
                "dateTime", task.eventEndAt().atZone(ZoneId.of(task.timeZone()))
                        .format(DateTimeFormatter.ISO_OFFSET_DATE_TIME),
                "timeZone", task.timeZone()));
        payload.put("attendees", List.of(Map.of("email", task.studentEmail())));
        payload.put("reminders", Map.of("useDefault", false, "overrides", List.of(
                Map.of("method", "popup", "minutes", 1440),
                Map.of("method", "popup", "minutes", 60))));
        return payload;
    }

    public record OAuthTokens(String accessToken, String refreshToken) {}
}

package com.example.app.controller;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

import com.example.app.config.SecurityConfig;
import com.example.app.service.GoogleCalendarConnectionService;
import com.example.app.service.GoogleCalendarException;
import com.example.app.service.GoogleOAuthUser;

/** External system 1 (Google Calendar): failures become a clear message or redirect, never a crash. */
@WebMvcTest(GoogleCalendarController.class)
@Import(SecurityConfig.class)
class GoogleCalendarControllerWebTest {
    @Autowired private MockMvc mvc;
    @MockBean private GoogleCalendarConnectionService connections;

    @Test
    void oauthCallback_googleUnavailable_redirectsWithErrorInsteadOfFailing() throws Exception {
        GoogleOAuthUser user = new GoogleOAuthUser(9L, "student@test.com");
        when(connections.consumeState("state-123")).thenReturn(user);
        doThrow(new GoogleCalendarException("Google authorization service is unavailable"))
                .when(connections).completeAuthorization(user, "auth-code");

        mvc.perform(get("/api/calendar/google/callback").param("code", "auth-code").param("state", "state-123"))
                .andExpect(status().isSeeOther())
                .andExpect(header().string("Location", "/student/registrations?calendar=error"));
    }

    @Test
    void oauthCallback_studentDeniedConsent_redirectsWithDenied() throws Exception {
        mvc.perform(get("/api/calendar/google/callback").param("error", "access_denied").param("state", "s"))
                .andExpect(status().isSeeOther())
                .andExpect(header().string("Location", "/student/registrations?calendar=denied"));
    }

    @Test
    @WithMockUser(username = "student@test.com", roles = "STUDENT")
    void connect_googleNotConfigured_returns503WithClearMessage() throws Exception {
        when(connections.authorizationUrl("student@test.com")).thenThrow(new ResponseStatusException(
                HttpStatus.SERVICE_UNAVAILABLE, "Google Calendar is not configured."));

        mvc.perform(get("/api/student/calendar/connect"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error").value("Google Calendar is not configured."));
    }
}

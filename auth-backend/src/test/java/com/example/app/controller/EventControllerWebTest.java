package com.example.app.controller;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

import com.example.app.config.SecurityConfig;
import com.example.app.dto.EventRegistrationResponse;
import com.example.app.service.EventService;

/**
 * HTTP-level tests for the core feature (event registration and QR attendance): they run the real
 * Spring Security filter chain, validation, and {@link GlobalExceptionHandler}, with the service mocked.
 */
@WebMvcTest(EventController.class)
@Import(SecurityConfig.class)
class EventControllerWebTest {
    @Autowired private MockMvc mvc;
    @MockBean private EventService service;

    @Test
    @WithMockUser(username = "student@test.com", roles = "STUDENT")
    void registerForEvent_validRequest_returns201WithTicket() throws Exception {
        when(service.register(4L, "student@test.com")).thenReturn(new EventRegistrationResponse(
                10L, 4L, "Campus cleanup", "Main quad", LocalDateTime.of(2027, 1, 10, 9, 0),
                LocalDateTime.of(2027, 1, 10, 11, 0), "APPROVED", LocalDateTime.now(),
                "0b6c7f7e-6f3e-4c36-9b8a-2f1c1c1f9a11", null));

        mvc.perform(post("/api/student/events/4/registrations").with(csrf()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.eventId").value(4))
                .andExpect(jsonPath("$.ticketCode").value("0b6c7f7e-6f3e-4c36-9b8a-2f1c1c1f9a11"));
    }

    @Test
    @WithMockUser(username = "organizer@test.com", roles = "ORGANIZER")
    void createEvent_blankTitleAndZeroCapacity_returns400WithFieldErrors() throws Exception {
        String body = """
                {"title":"","description":"Bring gloves","category":"Volunteering","location":"Main quad",
                 "startAt":"2030-01-10T09:00:00","endAt":"2030-01-10T11:00:00",
                 "capacity":0,"activityCredits":2}
                """;

        mvc.perform(post("/api/organizer/events").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").isNotEmpty())
                .andExpect(jsonPath("$.fields.title").exists())
                .andExpect(jsonPath("$.fields.capacity").exists())
                .andExpect(jsonPath("$.path").value("/api/organizer/events"));
        verify(service, never()).create(any(), anyString());
    }

    @Test
    @WithMockUser(username = "organizer@test.com", roles = "ORGANIZER")
    void createEvent_malformedJson_returns400() throws Exception {
        mvc.perform(post("/api/organizer/events").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"title\": "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Request body is missing or malformed"));
    }

    @Test
    void getRegistrations_notLoggedIn_returns401() throws Exception {
        mvc.perform(get("/api/student/registrations"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Authentication required"));
        verify(service, never()).studentRegistrations(anyString());
    }

    @Test
    @WithMockUser(username = "student@test.com", roles = "STUDENT")
    void organizerAndAdminEndpoints_asStudent_return403() throws Exception {
        mvc.perform(post("/api/organizer/events").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/events/pending"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("You do not have permission to access this resource"));
        verify(service, never()).pendingEvents();
    }

    @Test
    @WithMockUser(username = "other-organizer@test.com", roles = "ORGANIZER")
    void viewAttendance_ofAnotherOrganizersEvent_returns403() throws Exception {
        when(service.organizerAttendance(7L, "other-organizer@test.com"))
                .thenThrow(new ResponseStatusException(HttpStatus.FORBIDDEN, "You do not manage this event"));

        mvc.perform(get("/api/organizer/events/7/attendance"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("You do not manage this event"));
    }

    @Test
    @WithMockUser(username = "student@test.com", roles = "STUDENT")
    void registerForEvent_unknownEvent_returns404() throws Exception {
        when(service.register(999L, "student@test.com"))
                .thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Event not found"));

        mvc.perform(post("/api/student/events/999/registrations").with(csrf()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("Event not found"));
    }

    @Test
    @WithMockUser(username = "student@test.com", roles = "STUDENT")
    void registerForEvent_twice_returns409() throws Exception {
        when(service.register(4L, "student@test.com")).thenThrow(
                new ResponseStatusException(HttpStatus.CONFLICT, "You are already registered for this event"));

        mvc.perform(post("/api/student/events/4/registrations").with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("You are already registered for this event"));
    }

    @Test
    @WithMockUser(username = "student@test.com", roles = "STUDENT")
    void registerForEvent_nonNumericId_returns400() throws Exception {
        mvc.perform(post("/api/student/events/abc/registrations").with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Invalid value for 'eventId'"));
    }

    @Test
    @WithMockUser(username = "student@test.com", roles = "STUDENT")
    void registerForEvent_withoutCsrfToken_returns403() throws Exception {
        mvc.perform(post("/api/student/events/4/registrations"))
                .andExpect(status().isForbidden());
        verify(service, never()).register(any(), anyString());
    }

    @Test
    @WithMockUser(username = "student@test.com", roles = "STUDENT")
    void unexpectedServerError_returns500WithoutStackTraceOrInternalDetails() throws Exception {
        when(service.register(eq(4L), anyString()))
                .thenThrow(new IllegalStateException("jdbc:postgresql://db.internal password=secret"));

        mvc.perform(post("/api/student/events/4/registrations").with(csrf()))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.error").value("Something went wrong on our side. Please try again."))
                .andExpect(content().string(not(containsString("secret"))))
                .andExpect(content().string(not(containsString("IllegalStateException"))))
                .andExpect(content().string(not(containsString("at com.example"))));
    }

    @Test
    @WithMockUser(username = "student@test.com", roles = "STUDENT")
    void browseEvents_pageSizeTooLarge_returns400() throws Exception {
        when(service.browse(any(), any(), any(), any(), eq(0), eq(500))).thenThrow(
                new ResponseStatusException(HttpStatus.BAD_REQUEST, "Page size must be between 1 and 100"));

        mvc.perform(get("/api/events").param("size", "500"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Page size must be between 1 and 100"));
    }
}

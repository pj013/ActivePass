package com.example.app.service;

import com.example.app.model.CalendarSyncOperation;
import java.time.LocalDateTime;

public record CalendarSyncTask(
        Long id,
        Long registrationId,
        Long studentId,
        Long eventId,
        CalendarSyncOperation operation,
        String calendarEventId,
        String eventTitle,
        String eventDescription,
        String eventLocation,
        LocalDateTime eventStartAt,
        LocalDateTime eventEndAt,
        String studentEmail,
        String timeZone) {}

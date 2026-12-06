package com.example.app.model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

class CalendarSyncJobTest {
    @Test
    void retainsEventSnapshotAndRetriesOnlyUpToTheConfiguredLimit() {
        User student = new User("Taylor Student", "taylor@example.com", "hash", Role.STUDENT);
        User organizer = new User("Organizer", "organizer@example.com", "hash", Role.ORGANIZER);
        LocalDateTime startAt = LocalDateTime.of(2027, 5, 10, 9, 0);
        Event event = new Event("Campus cleanup", "Community service", "Volunteering", "Main quad",
                startAt, startAt.plusHours(2), 50, new BigDecimal("2"), null, organizer);
        EventRegistration registration = new EventRegistration(event, student);

        CalendarSyncJob job = CalendarSyncJob.create(registration, "Asia/Manila");
        for (int attempt = 0; attempt < 5; attempt++) {
            job.recordFailure("Calendar unavailable", 5);
        }

        assertEquals("Campus cleanup", job.getEventTitle());
        assertEquals("Community service", job.getEventDescription());
        assertEquals(startAt, job.getEventStartAt());
        assertEquals(CalendarSyncStatus.FAILED, job.getStatus());
        assertEquals(5, job.getAttempts());
    }
}

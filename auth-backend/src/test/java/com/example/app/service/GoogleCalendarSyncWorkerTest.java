package com.example.app.service;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.app.model.CalendarSyncOperation;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class GoogleCalendarSyncWorkerTest {
    @Mock private CalendarSyncJobService jobs;
    @Mock private GoogleCalendarConnectionService connections;
    @Mock private GoogleCalendarClient googleClient;
    @InjectMocks private GoogleCalendarSyncWorker worker;

    @Test
    void updatesCalendarEventAndCompletesSyncJob() {
        CalendarSyncTask task = new CalendarSyncTask(
                17L, 23L, 9L, 4L, CalendarSyncOperation.UPDATE, "calendar-event",
                "Updated event", "Updated description", "New location",
                LocalDateTime.now().plusDays(2), LocalDateTime.now().plusDays(2).plusHours(1),
                "student@example.com", "Asia/Manila");
        when(connections.isConfigured()).thenReturn(true);
        when(jobs.claimDueJobs()).thenReturn(List.of(task));
        when(connections.refreshAccessToken(9L)).thenReturn(Optional.of("access-token"));
        when(googleClient.updateEvent("access-token", task)).thenReturn("calendar-event");

        worker.processDueJobs();

        verify(googleClient).updateEvent("access-token", task);
        verify(jobs).completeSync(17L, "calendar-event");
    }

    @Test
    void googleCalendarOutage_isRecordedForRetryWithoutCrashingTheWorker() {
        CalendarSyncTask task = new CalendarSyncTask(
                18L, 24L, 9L, 4L, CalendarSyncOperation.CREATE, null,
                "Campus cleanup", "Bring gloves", "Main quad",
                LocalDateTime.now().plusDays(2), LocalDateTime.now().plusDays(2).plusHours(1),
                "student@example.com", "Asia/Manila");
        when(connections.isConfigured()).thenReturn(true);
        when(jobs.claimDueJobs()).thenReturn(List.of(task));
        when(connections.refreshAccessToken(9L)).thenReturn(Optional.of("access-token"));
        when(googleClient.createEvent("access-token", task))
                .thenThrow(new GoogleCalendarException("Google Calendar is unavailable"));

        org.junit.jupiter.api.Assertions.assertDoesNotThrow(() -> worker.processDueJobs());

        verify(jobs).recordFailure(18L, "Google Calendar is unavailable");
        verify(jobs, org.mockito.Mockito.never()).completeSync(org.mockito.ArgumentMatchers.anyLong(),
                org.mockito.ArgumentMatchers.anyString());
    }
}

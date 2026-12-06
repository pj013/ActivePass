package com.example.app.service;

import com.example.app.model.CalendarSyncOperation;
import java.time.DateTimeException;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@EnableScheduling
public class GoogleCalendarSyncWorker {
    private static final Logger logger = LoggerFactory.getLogger(GoogleCalendarSyncWorker.class);

    private final CalendarSyncJobService jobs;
    private final GoogleCalendarConnectionService connections;
    private final GoogleCalendarClient googleClient;

    public GoogleCalendarSyncWorker(
            CalendarSyncJobService jobs,
            GoogleCalendarConnectionService connections,
            GoogleCalendarClient googleClient) {
        this.jobs = jobs;
        this.connections = connections;
        this.googleClient = googleClient;
    }

    @Scheduled(fixedDelayString = "${app.google-calendar.sync-interval-ms:30000}")
    public void processDueJobs() {
        if (!connections.isConfigured()) return;
        for (CalendarSyncTask task : jobs.claimDueJobs()) {
            process(task);
        }
    }

    private void process(CalendarSyncTask task) {
        try {
            Optional<String> accessToken = connections.refreshAccessToken(task.studentId());
            if (accessToken.isEmpty()) {
                jobs.waitForConnection(task.id());
                return;
            }
            switch (task.operation()) {
                case CREATE -> {
                    String eventId = googleClient.createEvent(accessToken.get(), task);
                    jobs.completeSync(task.id(), eventId);
                }
                case UPDATE -> {
                    String eventId = googleClient.updateEvent(accessToken.get(), task);
                    jobs.completeSync(task.id(), eventId);
                }
                case DELETE -> {
                    googleClient.deleteEvent(accessToken.get(), task.calendarEventId());
                    jobs.completeDelete(task.id());
                }
            }
        } catch (GoogleCalendarException | IllegalStateException | DateTimeException ex) {
            logger.warn("Google Calendar sync job {} failed: {}", task.id(), ex.getMessage());
            jobs.recordFailure(task.id(), ex.getMessage());
        }
    }
}

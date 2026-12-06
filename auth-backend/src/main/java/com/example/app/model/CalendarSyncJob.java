package com.example.app.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

@Entity
@Table(name = "calendar_sync_jobs")
public class CalendarSyncJob {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long registrationId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false)
    private User student;

    @Column(nullable = false)
    private Long eventId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private CalendarSyncOperation operation;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private CalendarSyncStatus status;

    @Column(length = 256)
    private String calendarEventId;

    @Column(length = 120)
    private String eventTitle;

    @Column(length = 2000)
    private String eventDescription;

    @Column(length = 180)
    private String eventLocation;

    private LocalDateTime eventStartAt;
    private LocalDateTime eventEndAt;

    @Column(nullable = false, length = 254)
    private String studentEmail;

    @Column(nullable = false, length = 100)
    private String timeZone;

    @Column(nullable = false)
    private int attempts;

    private LocalDateTime nextAttemptAt;
    private LocalDateTime updatedAt;

    @Column(length = 1000)
    private String lastError;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected CalendarSyncJob() {}

    public static CalendarSyncJob create(EventRegistration registration, String timeZone) {
        return forRegistration(registration, timeZone, CalendarSyncOperation.CREATE);
    }

    public static CalendarSyncJob update(EventRegistration registration, String timeZone) {
        return forRegistration(registration, timeZone, CalendarSyncOperation.UPDATE);
    }

    private static CalendarSyncJob forRegistration(
            EventRegistration registration, String timeZone, CalendarSyncOperation operation) {
        CalendarSyncJob job = new CalendarSyncJob();
        Event event = registration.getEvent();
        job.registrationId = registration.getId();
        job.student = registration.getStudent();
        job.eventId = event.getId();
        job.operation = operation;
        job.status = CalendarSyncStatus.PENDING;
        job.eventTitle = event.getTitle();
        job.eventDescription = event.getDescription();
        job.eventLocation = event.getLocation();
        job.eventStartAt = event.getStartAt();
        job.eventEndAt = event.getEndAt();
        job.studentEmail = registration.getStudent().getEmail();
        job.timeZone = timeZone;
        job.nextAttemptAt = LocalDateTime.now();
        job.createdAt = LocalDateTime.now();
        job.updatedAt = job.createdAt;
        return job;
    }

    public static CalendarSyncJob delete(EventRegistration registration) {
        return delete(registration.getId(), registration.getStudent(), registration.getEvent().getId(),
                registration.getStudent().getEmail(), registration.getGoogleCalendarEventId());
    }

    public static CalendarSyncJob delete(
            Long registrationId, User student, Long eventId, String studentEmail, String calendarEventId) {
        CalendarSyncJob job = new CalendarSyncJob();
        job.registrationId = registrationId;
        job.student = student;
        job.eventId = eventId;
        job.operation = CalendarSyncOperation.DELETE;
        job.status = CalendarSyncStatus.PENDING;
        job.calendarEventId = calendarEventId;
        job.studentEmail = studentEmail;
        job.timeZone = "UTC";
        job.nextAttemptAt = LocalDateTime.now();
        job.createdAt = LocalDateTime.now();
        job.updatedAt = job.createdAt;
        return job;
    }

    public Long getId() { return id; }
    public Long getRegistrationId() { return registrationId; }
    public User getStudent() { return student; }
    public Long getEventId() { return eventId; }
    public CalendarSyncOperation getOperation() { return operation; }
    public CalendarSyncStatus getStatus() { return status; }
    public String getCalendarEventId() { return calendarEventId; }
    public String getEventTitle() { return eventTitle; }
    public String getEventDescription() { return eventDescription; }
    public String getEventLocation() { return eventLocation; }
    public LocalDateTime getEventStartAt() { return eventStartAt; }
    public LocalDateTime getEventEndAt() { return eventEndAt; }
    public String getStudentEmail() { return studentEmail; }
    public String getTimeZone() { return timeZone; }
    public int getAttempts() { return attempts; }
    public LocalDateTime getNextAttemptAt() { return nextAttemptAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public String getLastError() { return lastError; }
    public LocalDateTime getCreatedAt() { return createdAt; }

    public void markProcessing() {
        status = CalendarSyncStatus.PROCESSING;
        updatedAt = LocalDateTime.now();
    }

    public void waitForConnection() {
        status = CalendarSyncStatus.WAITING_FOR_CONNECTION;
        updatedAt = LocalDateTime.now();
    }

    public void complete() {
        status = CalendarSyncStatus.COMPLETED;
        lastError = null;
        nextAttemptAt = null;
        updatedAt = LocalDateTime.now();
    }

    public void cancel() {
        status = CalendarSyncStatus.CANCELLED;
        nextAttemptAt = null;
        updatedAt = LocalDateTime.now();
    }

    public void retryNow() {
        status = CalendarSyncStatus.RETRY;
        nextAttemptAt = LocalDateTime.now();
        updatedAt = LocalDateTime.now();
    }

    public void requeue() {
        status = CalendarSyncStatus.PENDING;
        attempts = 0;
        lastError = null;
        nextAttemptAt = LocalDateTime.now();
        updatedAt = LocalDateTime.now();
    }

    public void recordFailure(String error, int maxAttempts) {
        attempts++;
        lastError = error.length() > 1000 ? error.substring(0, 1000) : error;
        updatedAt = LocalDateTime.now();
        if (attempts >= maxAttempts) {
            status = CalendarSyncStatus.FAILED;
            nextAttemptAt = null;
            return;
        }
        status = CalendarSyncStatus.RETRY;
        long delayMinutes = Math.min(60, 1L << attempts);
        nextAttemptAt = updatedAt.plusMinutes(delayMinutes);
    }
}

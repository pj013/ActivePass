package com.example.app.service;

import com.example.app.model.CalendarSyncJob;
import com.example.app.model.CalendarSyncOperation;
import com.example.app.model.CalendarSyncStatus;
import com.example.app.model.EventRegistration;
import com.example.app.repository.CalendarSyncJobRepository;
import com.example.app.repository.EventRegistrationRepository;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class CalendarSyncJobService {
    private static final int MAX_ATTEMPTS = 5;
    private static final List<CalendarSyncStatus> CANCELLABLE_CREATE_STATUSES = List.of(
            CalendarSyncStatus.PENDING,
            CalendarSyncStatus.WAITING_FOR_CONNECTION,
            CalendarSyncStatus.RETRY,
            CalendarSyncStatus.FAILED,
            CalendarSyncStatus.PROCESSING);
    private static final List<CalendarSyncStatus> REPLACEABLE_UPDATE_STATUSES = List.of(
            CalendarSyncStatus.PENDING,
            CalendarSyncStatus.WAITING_FOR_CONNECTION,
            CalendarSyncStatus.RETRY,
            CalendarSyncStatus.FAILED);

    private final CalendarSyncJobRepository jobs;
    private final EventRegistrationRepository registrations;
    private final GoogleCalendarProperties properties;

    public CalendarSyncJobService(
            CalendarSyncJobRepository jobs,
            EventRegistrationRepository registrations,
            GoogleCalendarProperties properties) {
        this.jobs = jobs;
        this.registrations = registrations;
        this.properties = properties;
    }

    @Transactional
    public void enqueueCreate(EventRegistration registration) {
        jobs.save(CalendarSyncJob.create(registration, properties.getTimeZone()));
    }

    @Transactional
    public void enqueueCancellation(EventRegistration registration) {
        cancelPendingSyncJobs(registration);
        if (registration.getGoogleCalendarEventId() != null) {
            enqueueDelete(registration, registration.getGoogleCalendarEventId());
        }
    }

    @Transactional
    public void enqueueEventUpdates(Long eventId) {
        registrations.findByEvent_IdOrderByRegisteredAtAsc(eventId).forEach(registration -> {
            jobs.findByRegistrationIdAndOperationAndStatusIn(
                            registration.getId(), CalendarSyncOperation.UPDATE, REPLACEABLE_UPDATE_STATUSES)
                    .forEach(CalendarSyncJob::cancel);
            jobs.save(CalendarSyncJob.update(registration, properties.getTimeZone()));
        });
    }

    @Transactional
    public void enqueueEventCancellations(Long eventId) {
        registrations.findByEvent_IdOrderByRegisteredAtAsc(eventId)
                .forEach(this::enqueueCancellation);
    }

    @Transactional
    public List<CalendarSyncTask> claimDueJobs() {
        LocalDateTime now = LocalDateTime.now();
        jobs.findByStatusAndUpdatedAtBefore(CalendarSyncStatus.PROCESSING, now.minusMinutes(10))
                .forEach(CalendarSyncJob::retryNow);
        List<CalendarSyncTask> tasks = new ArrayList<>();
        jobs.findTop20ByStatusInAndNextAttemptAtLessThanEqualOrderByCreatedAtAsc(
                        List.of(CalendarSyncStatus.PENDING, CalendarSyncStatus.RETRY), now)
                .forEach(job -> {
                    if (job.getOperation() != CalendarSyncOperation.DELETE
                            && registrations.findById(job.getRegistrationId()).isEmpty()) {
                        job.cancel();
                        return;
                    }
                    job.markProcessing();
                    tasks.add(toTask(job));
                });
        return tasks;
    }

    @Transactional
    public void completeSync(Long jobId, String calendarEventId) {
        CalendarSyncJob job = job(jobId);
        EventRegistration registration = registrations.findById(job.getRegistrationId()).orElse(null);
        if (registration != null && !registration.getEvent().isArchived()) {
            registration.setGoogleCalendarEventId(calendarEventId);
        } else {
            enqueueDelete(job.getRegistrationId(), job.getStudent(), job.getEventId(),
                    job.getStudentEmail(), calendarEventId);
        }
        job.complete();
    }

    @Transactional
    public void completeDelete(Long jobId) {
        CalendarSyncJob job = job(jobId);
        registrations.findById(job.getRegistrationId()).ifPresent(registration -> {
            if (Objects.equals(job.getCalendarEventId(), registration.getGoogleCalendarEventId())) {
                registration.setGoogleCalendarEventId(null);
            }
        });
        job.complete();
    }

    @Transactional
    public void waitForConnection(Long jobId) {
        job(jobId).waitForConnection();
    }

    @Transactional
    public void recordFailure(Long jobId, String reason) {
        job(jobId).recordFailure(
                reason == null ? "Google Calendar request failed" : reason, MAX_ATTEMPTS);
    }

    @Transactional
    public void requeueWaitingForUser(Long userId) {
        jobs.findByStudent_IdAndStatusIn(userId,
                List.of(CalendarSyncStatus.WAITING_FOR_CONNECTION, CalendarSyncStatus.FAILED))
                .forEach(CalendarSyncJob::requeue);
    }

    private CalendarSyncJob job(Long jobId) {
        return jobs.findById(jobId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Calendar sync job not found"));
    }

    private void enqueueDelete(EventRegistration registration, String calendarEventId) {
        enqueueDelete(registration.getId(), registration.getStudent(), registration.getEvent().getId(),
                registration.getStudent().getEmail(), calendarEventId);
    }

    private void enqueueDelete(
            Long registrationId, com.example.app.model.User student,
            Long eventId, String studentEmail, String calendarEventId) {
        List<CalendarSyncJob> existingDeletes = jobs.findByRegistrationIdAndOperationAndStatusIn(
                registrationId, CalendarSyncOperation.DELETE, List.of(
                        CalendarSyncStatus.PENDING, CalendarSyncStatus.PROCESSING,
                        CalendarSyncStatus.WAITING_FOR_CONNECTION, CalendarSyncStatus.RETRY,
                        CalendarSyncStatus.COMPLETED, CalendarSyncStatus.FAILED));
        if (existingDeletes.isEmpty()) {
            jobs.save(CalendarSyncJob.delete(registrationId, student, eventId, studentEmail, calendarEventId));
        } else {
            existingDeletes.stream()
                    .filter(job -> job.getStatus() == CalendarSyncStatus.FAILED)
                    .forEach(CalendarSyncJob::requeue);
        }
    }

    private void cancelPendingSyncJobs(EventRegistration registration) {
        for (CalendarSyncOperation operation : List.of(
                CalendarSyncOperation.CREATE, CalendarSyncOperation.UPDATE)) {
            jobs.findByRegistrationIdAndOperationAndStatusIn(
                            registration.getId(), operation, CANCELLABLE_CREATE_STATUSES)
                    .forEach(syncJob -> {
                        if ((syncJob.getStatus() == CalendarSyncStatus.RETRY
                                || syncJob.getStatus() == CalendarSyncStatus.FAILED)
                                && syncJob.getAttempts() > 0) {
                            enqueueDelete(registration,
                                    GoogleCalendarEventIds.forRegistration(registration.getId()));
                        }
                        if (syncJob.getStatus() != CalendarSyncStatus.PROCESSING) {
                            syncJob.cancel();
                        }
                    });
        }
    }

    private static CalendarSyncTask toTask(CalendarSyncJob job) {
        return new CalendarSyncTask(job.getId(), job.getRegistrationId(), job.getStudent().getId(),
                job.getEventId(), job.getOperation(), job.getCalendarEventId(), job.getEventTitle(),
                job.getEventDescription(), job.getEventLocation(), job.getEventStartAt(),
                job.getEventEndAt(), job.getStudentEmail(), job.getTimeZone());
    }
}

package com.example.app.repository;

import com.example.app.model.CalendarSyncJob;
import com.example.app.model.CalendarSyncOperation;
import com.example.app.model.CalendarSyncStatus;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CalendarSyncJobRepository extends JpaRepository<CalendarSyncJob, Long> {
    List<CalendarSyncJob> findTop20ByStatusInAndNextAttemptAtLessThanEqualOrderByCreatedAtAsc(
            Collection<CalendarSyncStatus> statuses, LocalDateTime now);
    List<CalendarSyncJob> findByStatusAndUpdatedAtBefore(
            CalendarSyncStatus status, LocalDateTime cutoff);
    List<CalendarSyncJob> findByRegistrationIdAndOperationAndStatusIn(
            Long registrationId, CalendarSyncOperation operation, Collection<CalendarSyncStatus> statuses);
    List<CalendarSyncJob> findByStudent_IdAndStatusIn(
            Long studentId, Collection<CalendarSyncStatus> statuses);
}

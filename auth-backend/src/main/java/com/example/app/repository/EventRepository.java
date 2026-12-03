package com.example.app.repository;

import com.example.app.model.Event;
import com.example.app.model.EventStatus;
import jakarta.persistence.LockModeType;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EventRepository extends JpaRepository<Event, Long> {
    List<Event> findByStatusAndArchivedAtIsNullOrderByStartAtAsc(EventStatus status);
    List<Event> findByOrganizer_IdAndArchivedAtIsNullOrderByCreatedAtDesc(Long organizerId);
    List<Event> findByStatusAndArchivedAtIsNullOrderByCreatedAtAsc(EventStatus status);
    boolean existsByOrganizer_IdAndTitleIgnoreCaseAndLocationIgnoreCaseAndStartAtAndEndAtAndStatusIn(
            Long organizerId, String title, String location, LocalDateTime startAt, LocalDateTime endAt,
            Collection<EventStatus> statuses);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from Event e where e.id = :id")
    Optional<Event> findByIdForUpdate(@Param("id") Long id);
}

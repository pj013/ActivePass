package com.example.app.repository;

import com.example.app.model.Event;
import com.example.app.model.EventStatus;
import jakarta.persistence.LockModeType;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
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

    /**
     * Approved, non-archived events matching the optional filters, paged in the database.
     * Text arguments are lower-case LIKE patterns ("%term%"); pass "" to skip a filter.
     */
    @Query(value = """
            select e from Event e join e.organizer o
            where e.status = :status and e.archivedAt is null
              and (:keyword = '' or lower(e.title) like :keyword
                   or lower(e.description) like :keyword or lower(e.location) like :keyword)
              and (:category = '' or lower(e.category) like :category)
              and (:organizer = '' or lower(o.fullName) like :organizer)
              and (:filterByDate = false or (e.startAt >= :dayStart and e.startAt < :dayEnd))
            order by e.startAt asc, e.id asc
            """,
            countQuery = """
            select count(e) from Event e join e.organizer o
            where e.status = :status and e.archivedAt is null
              and (:keyword = '' or lower(e.title) like :keyword
                   or lower(e.description) like :keyword or lower(e.location) like :keyword)
              and (:category = '' or lower(e.category) like :category)
              and (:organizer = '' or lower(o.fullName) like :organizer)
              and (:filterByDate = false or (e.startAt >= :dayStart and e.startAt < :dayEnd))
            """)
    Page<Event> search(@Param("status") EventStatus status, @Param("keyword") String keyword,
            @Param("category") String category, @Param("organizer") String organizer,
            @Param("filterByDate") boolean filterByDate, @Param("dayStart") LocalDateTime dayStart,
            @Param("dayEnd") LocalDateTime dayEnd, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from Event e where e.id = :id")
    Optional<Event> findByIdForUpdate(@Param("id") Long id);
}

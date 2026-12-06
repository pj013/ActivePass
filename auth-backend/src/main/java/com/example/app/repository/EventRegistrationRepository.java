package com.example.app.repository;

import com.example.app.model.EventRegistration;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EventRegistrationRepository extends JpaRepository<EventRegistration, Long> {
    long countByEvent_Id(Long eventId);
    boolean existsByEvent_IdAndStudent_Id(Long eventId, Long studentId);
    List<EventRegistration> findByStudent_IdOrderByRegisteredAtDesc(Long studentId);
    List<EventRegistration> findAllByOrderByRegisteredAtDesc();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<EventRegistration> findByEvent_IdAndStudent_Id(Long eventId, Long studentId);
    List<EventRegistration> findByEvent_IdOrderByRegisteredAtAsc(Long eventId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<EventRegistration> findByEvent_IdAndTicketCode(Long eventId, String ticketCode);
}

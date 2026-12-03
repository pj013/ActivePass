package com.example.app.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.app.model.Event;
import com.example.app.model.EventRegistration;
import com.example.app.model.EventStatus;
import com.example.app.model.User;
import com.example.app.dto.EventRequest;
import com.example.app.repository.EventRegistrationRepository;
import com.example.app.repository.EventRepository;
import com.example.app.repository.UserRepository;
import java.time.LocalDateTime;
import java.math.BigDecimal;
import java.util.Set;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class EventServiceTest {
    @Mock private EventRepository events;
    @Mock private EventRegistrationRepository registrations;
    @Mock private UserRepository users;
    @Mock private Event event;
    @Mock private User student;

    private EventService service;

    @BeforeEach
    void setUp() {
        service = new EventService(events, registrations, users);
    }

    @Test
    void rejectsDuplicateEventSubmissionByTheSameOrganizer() {
        LocalDateTime startAt = LocalDateTime.of(2027, 1, 15, 15, 0);
        LocalDateTime endAt = LocalDateTime.of(2027, 1, 21, 21, 0);
        var organizer = org.mockito.Mockito.mock(User.class);
        when(users.findByEmailIgnoreCaseForUpdate("organizer@example.com")).thenReturn(Optional.of(organizer));
        when(organizer.getId()).thenReturn(12L);
        when(events.existsByOrganizer_IdAndTitleIgnoreCaseAndLocationIgnoreCaseAndStartAtAndEndAtAndStatusIn(
                12L, "The International", "SM Arena", startAt, endAt,
                Set.of(EventStatus.PENDING_APPROVAL, EventStatus.APPROVED))).thenReturn(true);
        EventRequest request = new EventRequest("The International", "Dota 2 Tournament", "Esports",
                "SM Arena", startAt, endAt, 500, new BigDecimal("5"), null);

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.create(request, "organizer@example.com"));

        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        assertEquals("You have already submitted this event", error.getReason());
        verify(events, never()).save(any(Event.class));
    }

    @Test
    void archivesApprovedEventWithoutDeletingItsRegistrations() {
        when(events.findByIdForUpdate(4L)).thenReturn(Optional.of(event));
        when(event.getStatus()).thenReturn(EventStatus.APPROVED);

        service.archive(4L);

        verify(event).archive();
        verify(registrations, never()).delete(any(EventRegistration.class));
    }

    @Test
    void refusesToArchiveAnEventThatIsNotApproved() {
        when(events.findByIdForUpdate(4L)).thenReturn(Optional.of(event));
        when(event.getStatus()).thenReturn(EventStatus.PENDING_APPROVAL);

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.archive(4L));

        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        verify(event, never()).archive();
    }

    @Test
    void registersStudentWhenAnApprovedEventHasSpace() {
        givenEvent(EventStatus.APPROVED);
        when(student.getId()).thenReturn(9L);
        when(event.getCapacity()).thenReturn(1);
        when(event.getId()).thenReturn(4L);
        when(event.getTitle()).thenReturn("Campus cleanup");
        when(event.getLocation()).thenReturn("Main quad");
        when(event.getStartAt()).thenReturn(LocalDateTime.now().plusDays(2));
        when(event.getEndAt()).thenReturn(LocalDateTime.now().plusDays(2).plusHours(1));
        when(registrations.existsByEvent_IdAndStudent_Id(4L, 9L)).thenReturn(false);
        when(registrations.countByEvent_Id(4L)).thenReturn(0L);
        when(registrations.save(any(EventRegistration.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var response = service.register(4L, "student@example.com");

        assertEquals(4L, response.eventId());
        assertEquals("Campus cleanup", response.eventTitle());
        verify(registrations).save(any(EventRegistration.class));
    }

    @Test
    void rejectsDuplicateRegistration() {
        givenEvent(EventStatus.APPROVED);
        when(student.getId()).thenReturn(9L);
        when(registrations.existsByEvent_IdAndStudent_Id(4L, 9L)).thenReturn(true);

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.register(4L, "student@example.com"));

        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        verify(registrations, never()).save(any(EventRegistration.class));
    }

    @Test
    void rejectsRegistrationWhenCapacityIsReached() {
        givenEvent(EventStatus.APPROVED);
        when(student.getId()).thenReturn(9L);
        when(event.getCapacity()).thenReturn(1);
        when(registrations.existsByEvent_IdAndStudent_Id(4L, 9L)).thenReturn(false);
        when(registrations.countByEvent_Id(4L)).thenReturn(1L);

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.register(4L, "student@example.com"));

        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        verify(registrations, never()).save(any(EventRegistration.class));
    }

    @Test
    void refusesRegistrationBeforeEventApproval() {
        givenEvent(EventStatus.PENDING_APPROVAL);

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.register(4L, "student@example.com"));

        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        verify(registrations, never()).save(any(EventRegistration.class));
    }

    private void givenEvent(EventStatus status) {
        when(users.findByEmailIgnoreCase("student@example.com")).thenReturn(Optional.of(student));
        when(events.findByIdForUpdate(4L)).thenReturn(Optional.of(event));
        when(event.getStatus()).thenReturn(status);
    }
}

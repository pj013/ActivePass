package com.example.app.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.app.model.Event;
import com.example.app.model.EventRegistration;
import com.example.app.model.Role;
import com.example.app.model.EventStatus;
import com.example.app.model.User;
import com.example.app.dto.EventRequest;
import com.example.app.email.NotificationService;
import com.example.app.repository.EventRegistrationRepository;
import com.example.app.repository.EventRepository;
import com.example.app.repository.UserRepository;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class EventServiceTest {
    @Mock private EventRepository events;
    @Mock private EventRegistrationRepository registrations;
    @Mock private UserRepository users;
    @Mock private CalendarSyncJobService calendarJobs;
    @Mock private NotificationService notifications;
    @Mock private Event event;
    @Mock private User student;
    @Mock private User organizer;
    @InjectMocks private EventService service;

    @Test
    void rejectsDuplicateEventSubmissionByTheSameOrganizer() {
        LocalDateTime startAt = LocalDateTime.of(2027, 1, 15, 15, 0);
        LocalDateTime endAt = LocalDateTime.of(2027, 1, 21, 21, 0);
        var mockOrganizer = org.mockito.Mockito.mock(User.class);
        when(users.findByEmailIgnoreCaseForUpdate("organizer@example.com")).thenReturn(Optional.of(mockOrganizer));
        when(mockOrganizer.getId()).thenReturn(12L);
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
    void updatesOwnedEventAndQueuesCalendarRefreshes() {
        User eventOrganizer = new User("Event Organizer", "organizer@example.com", "hash", Role.ORGANIZER);
        Event existingEvent = new Event("Campus cleanup", "Old details", "Volunteering", "Main quad",
                LocalDateTime.now().plusDays(5), LocalDateTime.now().plusDays(5).plusHours(2),
                10, new BigDecimal("2"), null, eventOrganizer);
        existingEvent.setStatus(EventStatus.APPROVED);
        when(users.findByEmailIgnoreCase("organizer@example.com")).thenReturn(Optional.of(eventOrganizer));
        when(events.findByIdForUpdate(4L)).thenReturn(Optional.of(existingEvent));
        when(registrations.countByEvent_Id(4L)).thenReturn(2L);
        EventRequest request = new EventRequest("Updated cleanup", "Updated details", "Volunteering",
                "New quad", LocalDateTime.now().plusDays(6), LocalDateTime.now().plusDays(6).plusHours(2),
                8, new BigDecimal("3"), null);

        var response = service.updateEvent(4L, request, "organizer@example.com");

        assertEquals("Updated cleanup", response.title());
        assertEquals("New quad", response.location());
        assertEquals(new BigDecimal("3"), response.activityCredits());
        verify(calendarJobs).enqueueEventUpdates(4L);
    }

    @Test
    void archivesApprovedEventWithoutDeletingItsRegistrations() {
        when(events.findByIdForUpdate(4L)).thenReturn(Optional.of(event));
        when(event.getStatus()).thenReturn(EventStatus.APPROVED);

        service.archive(4L);

        verify(event).archive();
        verify(calendarJobs).enqueueEventCancellations(4L);
        verify(notifications).eventCancelled(List.of());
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
        assertNotNull(response.ticketCode());
        verify(registrations).save(any(EventRegistration.class));
        verify(calendarJobs).enqueueCreate(any(EventRegistration.class));
        verify(notifications).ticketIssued(any(EventRegistration.class));
    }

    @Test
    void emailsTicketForAnExistingRegistration() {
        when(users.findByEmailIgnoreCase("student@example.com")).thenReturn(Optional.of(student));
        when(student.getId()).thenReturn(9L);
        EventRegistration registration = org.mockito.Mockito.mock(EventRegistration.class);
        when(registrations.findByEvent_IdAndStudent_Id(4L, 9L)).thenReturn(Optional.of(registration));

        service.emailTicket(4L, "student@example.com");

        verify(notifications).ticketIssued(registration);
    }

    @Test
    void refusesToEmailTicketThatWasAlreadyUsed() {
        when(users.findByEmailIgnoreCase("student@example.com")).thenReturn(Optional.of(student));
        when(student.getId()).thenReturn(9L);
        EventRegistration registration = org.mockito.Mockito.mock(EventRegistration.class);
        when(registration.getAttendedAt()).thenReturn(LocalDateTime.now());
        when(registrations.findByEvent_IdAndStudent_Id(4L, 9L)).thenReturn(Optional.of(registration));

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.emailTicket(4L, "student@example.com"));

        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        verify(notifications, never()).ticketIssued(any());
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

    @Test
    void checksInValidTicketForItsOrganizer() {
        givenOrganizerEvent();
        when(event.isArchived()).thenReturn(false);
        when(event.getActivityCredits()).thenReturn(new BigDecimal("3.5"));
        when(student.getFullName()).thenReturn("Taylor Student");
        when(event.getTitle()).thenReturn("Campus cleanup");
        EventRegistration registration = new EventRegistration(event, student);
        when(registrations.findByEvent_IdAndTicketCode(4L, "ticket-code"))
                .thenReturn(Optional.of(registration));

        var response = service.checkIn(4L, " ticket-code ", "organizer@example.com");

        assertEquals("Taylor Student", response.studentName());
        assertEquals("Campus cleanup", response.eventTitle());
        assertNotNull(response.attendedAt());
        assertEquals(new BigDecimal("3.5"), registration.getAwardedCredits());
        verify(registrations).findByEvent_IdAndTicketCode(4L, "ticket-code");
    }

    @Test
    void rejectsAlreadyCheckedInTicket() {
        givenOrganizerEvent();
        when(event.isArchived()).thenReturn(false);
        EventRegistration registration = new EventRegistration(event, student);
        registration.markAttended();
        when(registrations.findByEvent_IdAndTicketCode(4L, registration.getTicketCode()))
                .thenReturn(Optional.of(registration));

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.checkIn(4L, registration.getTicketCode(), "organizer@example.com"));

        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        assertEquals("This ticket has already been checked in", error.getReason());
    }

    @Test
    void refusesCheckInForAnotherOrganizersEvent() {
        when(users.findByEmailIgnoreCase("organizer@example.com")).thenReturn(Optional.of(organizer));
        when(organizer.getId()).thenReturn(12L);
        when(events.findById(4L)).thenReturn(Optional.of(event));
        when(event.getOrganizer()).thenReturn(student);
        when(student.getId()).thenReturn(20L);

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.checkIn(4L, "ticket-code", "organizer@example.com"));

        assertEquals(HttpStatus.FORBIDDEN, error.getStatusCode());
        verify(registrations, never()).findByEvent_IdAndTicketCode(4L, "ticket-code");
    }

    @Test
    void organizerAttendanceListsAllRegistrantsAndTheirAttendance() {
        givenOrganizerEvent();
        when(event.getId()).thenReturn(4L);
        when(event.getTitle()).thenReturn("Campus cleanup");
        when(event.getDescription()).thenReturn("Community cleanup");
        when(event.getCategory()).thenReturn("Volunteering");
        when(event.getLocation()).thenReturn("Main quad");
        when(event.getStartAt()).thenReturn(LocalDateTime.of(2027, 1, 15, 10, 0));
        when(event.getEndAt()).thenReturn(LocalDateTime.of(2027, 1, 15, 12, 0));
        when(event.getCapacity()).thenReturn(10);
        when(event.getActivityCredits()).thenReturn(new BigDecimal("2"));
        when(event.getOrganizer()).thenReturn(organizer);
        when(organizer.getFullName()).thenReturn("Event Organizer");
        when(event.getCreatedAt()).thenReturn(LocalDateTime.of(2026, 12, 1, 9, 0));
        when(registrations.countByEvent_Id(4L)).thenReturn(2L);

        User checkedInStudent = new User("Taylor Student", "taylor@example.com", "hash", null);
        EventRegistration checkedIn = new EventRegistration(event, checkedInStudent);
        checkedIn.markAttended();
        EventRegistration notCheckedIn = new EventRegistration(event, student);
        when(registrations.findByEvent_IdOrderByRegisteredAtAsc(4L))
                .thenReturn(List.of(checkedIn, notCheckedIn));

        var response = service.organizerAttendance(4L, "organizer@example.com");

        assertEquals("Campus cleanup", response.event().title());
        assertEquals(2, response.event().registeredCount());
        assertEquals(2, response.attendees().size());
        assertEquals("Taylor Student", response.attendees().get(0).studentName());
        assertNotNull(response.attendees().get(0).attendedAt());
        assertNull(response.attendees().get(1).attendedAt());
    }

    @Test
    void studentParticipationTotalsCreditsAwardedAtCheckIn() {
        User reportStudent = new User("Taylor Student", "taylor@example.com", "hash", Role.STUDENT);
        User eventOrganizer = new User("Event Organizer", "organizer@example.com", "hash", Role.ORGANIZER);
        Event pastEvent = new Event("Campus cleanup", "Community cleanup", "Volunteering", "Main quad",
                LocalDateTime.of(2027, 1, 15, 10, 0), LocalDateTime.of(2027, 1, 15, 12, 0),
                10, new BigDecimal("8"), null, eventOrganizer);
        EventRegistration attended = new EventRegistration(pastEvent, reportStudent);
        attended.markAttended(new BigDecimal("2.5"));
        EventRegistration notAttended = new EventRegistration(pastEvent, reportStudent);
        when(users.findByEmailIgnoreCase("taylor@example.com")).thenReturn(Optional.of(reportStudent));
        when(registrations.findByStudent_IdOrderByRegisteredAtDesc(null))
                .thenReturn(List.of(attended, notAttended));

        var response = service.studentParticipation("taylor@example.com");

        assertEquals(1, response.records().size());
        assertEquals(new BigDecimal("2.5"), response.records().get(0).creditsAwarded());
        assertEquals(new BigDecimal("2.5"), response.totalCredits());
    }

    @Test
    void adminParticipationFiltersByStudentEventOrganizerAndEventDate() {
        User eventOrganizer = new User("Club Organizer", "club@example.com", "hash", Role.ORGANIZER);
        User matchingStudent = new User("Taylor Student", "taylor@example.com", "hash", Role.STUDENT);
        User otherStudent = new User("Other Student", "other@example.com", "hash", Role.STUDENT);
        Event matchingEvent = new Event("Campus Cleanup", "Community cleanup", "Volunteering", "Main quad",
                LocalDateTime.of(2027, 1, 15, 10, 0), LocalDateTime.of(2027, 1, 15, 12, 0),
                10, new BigDecimal("2"), null, eventOrganizer);
        Event otherEvent = new Event("Sports Day", "Sports event", "Sports", "Gym",
                LocalDateTime.of(2027, 2, 15, 10, 0), LocalDateTime.of(2027, 2, 15, 12, 0),
                10, new BigDecimal("1"), null, eventOrganizer);
        EventRegistration matching = new EventRegistration(matchingEvent, matchingStudent);
        matching.markAttended();
        EventRegistration other = new EventRegistration(otherEvent, otherStudent);
        when(registrations.findAllByOrderByRegisteredAtDesc()).thenReturn(List.of(other, matching));

        var response = service.adminParticipation("taylor", "cleanup", "club", LocalDate.of(2027, 1, 1),
                LocalDate.of(2027, 1, 31));

        assertEquals(1, response.size());
        assertEquals("taylor@example.com", response.get(0).studentEmail());
        assertEquals("Campus Cleanup", response.get(0).eventTitle());
        assertEquals("ATTENDED", response.get(0).status());
    }

    @Test
    void refusesAttendanceDetailsForAnotherOrganizersEvent() {
        when(users.findByEmailIgnoreCase("organizer@example.com")).thenReturn(Optional.of(organizer));
        when(organizer.getId()).thenReturn(12L);
        when(events.findById(4L)).thenReturn(Optional.of(event));
        when(event.getOrganizer()).thenReturn(student);
        when(student.getId()).thenReturn(20L);

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.organizerAttendance(4L, "organizer@example.com"));

        assertEquals(HttpStatus.FORBIDDEN, error.getStatusCode());
        verify(registrations, never()).findByEvent_IdOrderByRegisteredAtAsc(4L);
    }

    @Test
    void refusesToCancelRegistrationAfterCheckIn() {
        when(users.findByEmailIgnoreCase("student@example.com")).thenReturn(Optional.of(student));
        when(student.getId()).thenReturn(9L);
        EventRegistration registration = org.mockito.Mockito.mock(EventRegistration.class);
        when(registration.getAttendedAt()).thenReturn(LocalDateTime.now());
        when(registrations.findByEvent_IdAndStudent_Id(4L, 9L)).thenReturn(Optional.of(registration));

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.cancelRegistration(4L, "student@example.com"));

        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        assertEquals("You cannot cancel a registration after checking in", error.getReason());
        verify(registrations, never()).delete(registration);
        verify(calendarJobs, never()).enqueueCancellation(registration);
    }

    @Test
    void queuesCalendarRemovalBeforeCancellingRegistration() {
        when(users.findByEmailIgnoreCase("student@example.com")).thenReturn(Optional.of(student));
        when(student.getId()).thenReturn(9L);
        EventRegistration registration = org.mockito.Mockito.mock(EventRegistration.class);
        when(registration.getAttendedAt()).thenReturn(null);
        when(registrations.findByEvent_IdAndStudent_Id(4L, 9L)).thenReturn(Optional.of(registration));

        service.cancelRegistration(4L, "student@example.com");

        verify(calendarJobs).enqueueCancellation(registration);
        verify(notifications).registrationCancelled(registration);
        verify(registrations).delete(registration);
    }

    private void givenOrganizerEvent() {
        when(users.findByEmailIgnoreCase("organizer@example.com")).thenReturn(Optional.of(organizer));
        when(organizer.getId()).thenReturn(12L);
        when(events.findById(4L)).thenReturn(Optional.of(event));
        when(event.getOrganizer()).thenReturn(organizer);
        when(event.getStatus()).thenReturn(EventStatus.APPROVED);
    }

    private void givenEvent(EventStatus status) {
        when(users.findByEmailIgnoreCase("student@example.com")).thenReturn(Optional.of(student));
        when(events.findByIdForUpdate(4L)).thenReturn(Optional.of(event));
        when(event.getStatus()).thenReturn(status);
    }
}

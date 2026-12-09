package com.example.app.service;

import com.example.app.dto.EventDecisionRequest;
import com.example.app.dto.AttendanceCheckInResponse;
import com.example.app.dto.EventAttendeeResponse;
import com.example.app.dto.OrganizerAttendanceResponse;
import com.example.app.dto.EventRegistrationResponse;
import com.example.app.dto.EventRequest;
import com.example.app.dto.EventResponse;
import com.example.app.dto.PageResponse;
import com.example.app.dto.ParticipationReportRow;
import com.example.app.dto.StudentParticipationResponse;
import com.example.app.email.NotificationService;
import com.example.app.model.Event;
import com.example.app.model.EventRegistration;
import com.example.app.model.EventStatus;
import com.example.app.model.User;
import com.example.app.repository.EventRegistrationRepository;
import com.example.app.repository.EventRepository;
import com.example.app.repository.UserRepository;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class EventService {
    private final EventRepository events;
    private final EventRegistrationRepository registrations;
    private final UserRepository users;
    private final CalendarSyncJobService calendarJobs;
    private final NotificationService notifications;

    public EventService(
            EventRepository events, EventRegistrationRepository registrations,
            UserRepository users, CalendarSyncJobService calendarJobs,
            NotificationService notifications) {
        this.events = events;
        this.registrations = registrations;
        this.users = users;
        this.calendarJobs = calendarJobs;
        this.notifications = notifications;
    }

    public static final int MAX_PAGE_SIZE = 100;

    @Transactional(readOnly = true)
    public PageResponse<EventResponse> browse(String keyword, String category, LocalDate date, String organizer,
            int page, int size) {
        if (page < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Page must be 0 or greater");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Page size must be between 1 and " + MAX_PAGE_SIZE);
        }
        LocalDateTime dayStart = date == null ? LocalDateTime.of(1970, 1, 1, 0, 0) : date.atStartOfDay();
        Page<Event> results = events.search(EventStatus.APPROVED, likePattern(keyword), likePattern(category),
                likePattern(organizer), date != null, dayStart, dayStart.plusDays(1), PageRequest.of(page, size));
        return PageResponse.from(results, this::response);
    }

    @Transactional
    public EventResponse create(EventRequest request, String email) {
        if (!request.endAt().isAfter(request.startAt())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Event end must be after its start");
        }
        User organizer = users.findByEmailIgnoreCaseForUpdate(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        String title = request.title().trim();
        String location = request.location().trim();
        if (events.existsByOrganizer_IdAndTitleIgnoreCaseAndLocationIgnoreCaseAndStartAtAndEndAtAndStatusIn(
                organizer.getId(), title, location, request.startAt(), request.endAt(),
                Set.of(EventStatus.PENDING_APPROVAL, EventStatus.APPROVED))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "You have already submitted this event");
        }
        Event event = new Event(title, request.description().trim(),
                request.category().trim(), location, request.startAt(), request.endAt(),
                request.capacity(), request.activityCredits(), blankToNull(request.posterUrl()), organizer);
        return response(events.save(event));
    }

    @Transactional
    public EventResponse updateEvent(Long eventId, EventRequest request, String email) {
        if (!request.endAt().isAfter(request.startAt())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Event end must be after its start");
        }
        User organizer = user(email);
        Event event = events.findByIdForUpdate(eventId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Event not found"));
        if (!Objects.equals(event.getOrganizer().getId(), organizer.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You do not manage this event");
        }
        if (event.getStatus() != EventStatus.APPROVED || event.isArchived()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only approved events can be edited");
        }
        if (request.capacity() < registrations.countByEvent_Id(eventId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Capacity cannot be lower than the current number of registrations");
        }
        event.updateDetails(request.title().trim(), request.description().trim(),
                request.category().trim(), request.location().trim(), request.startAt(), request.endAt(),
                request.capacity(), request.activityCredits(), blankToNull(request.posterUrl()));
        calendarJobs.enqueueEventUpdates(eventId);
        notifications.eventUpdated(registrations.findByEvent_IdOrderByRegisteredAtAsc(eventId));
        return response(event);
    }

    @Transactional(readOnly = true)
    public List<EventResponse> organizerEvents(String email) {
        User organizer = user(email);
        return events.findByOrganizer_IdAndArchivedAtIsNullOrderByCreatedAtDesc(organizer.getId()).stream()
                .map(this::response)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<EventResponse> pendingEvents() {
        return events.findByStatusAndArchivedAtIsNullOrderByCreatedAtAsc(EventStatus.PENDING_APPROVAL).stream()
                .map(this::response)
                .toList();
    }

    @Transactional
    public EventResponse decide(Long eventId, EventDecisionRequest request) {
        if (request.status() != EventStatus.APPROVED && request.status() != EventStatus.REJECTED) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Decision must approve or reject the event");
        }
        Event event = events.findById(eventId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Event not found"));
        if (event.getStatus() != EventStatus.PENDING_APPROVAL) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This event has already been reviewed");
        }
        event.setStatus(request.status());
        notifications.eventDecided(event);
        return response(event);
    }

    @Transactional
    public void archive(Long eventId) {
        Event event = events.findByIdForUpdate(eventId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Event not found"));
        if (event.getStatus() != EventStatus.APPROVED || event.isArchived()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only approved events can be removed");
        }
        calendarJobs.enqueueEventCancellations(eventId);
        notifications.eventCancelled(registrations.findByEvent_IdOrderByRegisteredAtAsc(eventId));
        event.archive();
    }

    @Transactional
    public EventRegistrationResponse register(Long eventId, String email) {
        User student = user(email);
        Event event = events.findByIdForUpdate(eventId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Event not found"));
        if (event.getStatus() != EventStatus.APPROVED || event.isArchived()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This event is not open for registration");
        }
        if (registrations.existsByEvent_IdAndStudent_Id(eventId, student.getId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "You are already registered for this event");
        }
        if (registrations.countByEvent_Id(eventId) >= event.getCapacity()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This event has reached capacity");
        }
        EventRegistration registration = registrations.save(new EventRegistration(event, student));
        calendarJobs.enqueueCreate(registration);
        notifications.ticketIssued(registration);
        return EventRegistrationResponse.from(registration);
    }

    @Transactional
    public void emailTicket(Long eventId, String email) {
        User student = user(email);
        EventRegistration registration = registrations.findByEvent_IdAndStudent_Id(eventId, student.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "No registration found for this event"));
        if (registration.getAttendedAt() != null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This ticket has already been checked in");
        }
        if (registration.ensureTicketCode()) registrations.save(registration);
        notifications.ticketIssued(registration);
    }

    @Transactional
    public List<EventRegistrationResponse> studentRegistrations(String email) {
        User student = user(email);
        return registrations.findByStudent_IdOrderByRegisteredAtDesc(student.getId()).stream()
                .map(registration -> {
                    if (registration.ensureTicketCode()) registrations.save(registration);
                    return EventRegistrationResponse.from(registration);
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public StudentParticipationResponse studentParticipation(String email) {
        User student = user(email);
        List<ParticipationReportRow> records = registrations
                .findByStudent_IdOrderByRegisteredAtDesc(student.getId()).stream()
                .filter(registration -> registration.getAttendedAt() != null)
                .map(ParticipationReportRow::from)
                .toList();
        BigDecimal totalCredits = records.stream()
                .map(ParticipationReportRow::creditsAwarded)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return new StudentParticipationResponse(records, totalCredits);
    }

    @Transactional(readOnly = true)
    public List<ParticipationReportRow> adminParticipation(
            String studentQuery, String eventQuery, String organizerQuery,
            LocalDate from, LocalDate to) {
        String normalizedStudent = normalize(studentQuery);
        String normalizedEvent = normalize(eventQuery);
        String normalizedOrganizer = normalize(organizerQuery);
        return registrations.findAllByOrderByRegisteredAtDesc().stream()
                .filter(registration -> normalizedStudent.isEmpty()
                        || contains(registration.getStudent().getFullName(), normalizedStudent)
                        || contains(registration.getStudent().getEmail(), normalizedStudent))
                .filter(registration -> normalizedEvent.isEmpty()
                        || contains(registration.getEvent().getTitle(), normalizedEvent))
                .filter(registration -> normalizedOrganizer.isEmpty()
                        || contains(registration.getEvent().getOrganizer().getFullName(), normalizedOrganizer)
                        || contains(registration.getEvent().getOrganizer().getEmail(), normalizedOrganizer))
                .filter(registration -> from == null
                        || !registration.getEvent().getStartAt().toLocalDate().isBefore(from))
                .filter(registration -> to == null
                        || !registration.getEvent().getStartAt().toLocalDate().isAfter(to))
                .map(ParticipationReportRow::from)
                .collect(Collectors.toList());
    }

    @Transactional
    public AttendanceCheckInResponse checkIn(Long eventId, String ticketCode, String email) {
        User organizer = user(email);
        Event event = events.findById(eventId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Event not found"));
        if (!Objects.equals(event.getOrganizer().getId(), organizer.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You do not manage this event");
        }
        if (event.getStatus() != EventStatus.APPROVED || event.isArchived()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This event is not open for check-in");
        }
        String normalizedCode = ticketCode.trim();
        EventRegistration registration = registrations.findByEvent_IdAndTicketCode(eventId, normalizedCode)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "This ticket is not valid for the selected event"));
        if (registration.getAttendedAt() != null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This ticket has already been checked in");
        }
        registration.markAttended(event.getActivityCredits());
        return AttendanceCheckInResponse.from(registration);
    }

    @Transactional(readOnly = true)
    public OrganizerAttendanceResponse organizerAttendance(Long eventId, String email) {
        User organizer = user(email);
        Event event = events.findById(eventId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Event not found"));
        if (!Objects.equals(event.getOrganizer().getId(), organizer.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You do not manage this event");
        }
        List<EventAttendeeResponse> attendees = registrations
                .findByEvent_IdOrderByRegisteredAtAsc(eventId).stream()
                .map(EventAttendeeResponse::from)
                .toList();
        return new OrganizerAttendanceResponse(response(event), attendees);
    }

    @Transactional
    public void cancelRegistration(Long eventId, String email) {
        User student = user(email);
        EventRegistration registration = registrations.findByEvent_IdAndStudent_Id(eventId, student.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "No registration found for this event"));
        if (registration.getAttendedAt() != null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "You cannot cancel a registration after checking in");
        }
        calendarJobs.enqueueCancellation(registration);
        notifications.registrationCancelled(registration);
        registrations.delete(registration);
    }

    private EventResponse response(Event event) {
        return EventResponse.from(event, Math.toIntExact(registrations.countByEvent_Id(event.getId())));
    }

    private User user(String email) {
        return users.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    /** "%term%" for a case-insensitive LIKE, or "" when the filter is unused. User-typed LIKE wildcards are dropped. */
    private static String likePattern(String value) {
        String normalized = normalize(value);
        if (normalized.isEmpty()) return "";
        return "%" + normalized.replace("\\", "").replace("%", "").replace("_", "") + "%";
    }

    private static boolean contains(String value, String query) {
        return value.toLowerCase(Locale.ROOT).contains(query);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}

package com.example.app.service;

import com.example.app.dto.EventDecisionRequest;
import com.example.app.dto.EventRegistrationResponse;
import com.example.app.dto.EventRequest;
import com.example.app.dto.EventResponse;
import com.example.app.model.Event;
import com.example.app.model.EventRegistration;
import com.example.app.model.EventStatus;
import com.example.app.model.User;
import com.example.app.repository.EventRegistrationRepository;
import com.example.app.repository.EventRepository;
import com.example.app.repository.UserRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class EventService {
    private final EventRepository events;
    private final EventRegistrationRepository registrations;
    private final UserRepository users;

    public EventService(EventRepository events, EventRegistrationRepository registrations, UserRepository users) {
        this.events = events;
        this.registrations = registrations;
        this.users = users;
    }

    @Transactional(readOnly = true)
    public List<EventResponse> browse(String keyword, String category, LocalDate date, String organizer) {
        String normalizedKeyword = normalize(keyword);
        String normalizedCategory = normalize(category);
        String normalizedOrganizer = normalize(organizer);
        return events.findByStatusAndArchivedAtIsNullOrderByStartAtAsc(EventStatus.APPROVED).stream()
                .filter(event -> normalizedKeyword.isEmpty()
                        || contains(event.getTitle(), normalizedKeyword)
                        || contains(event.getDescription(), normalizedKeyword)
                        || contains(event.getLocation(), normalizedKeyword))
                .filter(event -> normalizedCategory.isEmpty() || contains(event.getCategory(), normalizedCategory))
                .filter(event -> date == null || event.getStartAt().toLocalDate().equals(date))
                .filter(event -> normalizedOrganizer.isEmpty()
                        || contains(event.getOrganizer().getFullName(), normalizedOrganizer))
                .map(this::response)
                .toList();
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
        return response(event);
    }

    @Transactional
    public void archive(Long eventId) {
        Event event = events.findByIdForUpdate(eventId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Event not found"));
        if (event.getStatus() != EventStatus.APPROVED || event.isArchived()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only approved events can be removed");
        }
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
        return EventRegistrationResponse.from(registrations.save(new EventRegistration(event, student)));
    }

    @Transactional(readOnly = true)
    public List<EventRegistrationResponse> studentRegistrations(String email) {
        User student = user(email);
        return registrations.findByStudent_IdOrderByRegisteredAtDesc(student.getId()).stream()
                .map(EventRegistrationResponse::from)
                .toList();
    }

    @Transactional
    public void cancelRegistration(Long eventId, String email) {
        User student = user(email);
        EventRegistration registration = registrations.findByEvent_IdAndStudent_Id(eventId, student.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "No registration found for this event"));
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

    private static boolean contains(String value, String query) {
        return value.toLowerCase(Locale.ROOT).contains(query);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}

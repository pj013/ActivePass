package com.example.app.controller;

import com.example.app.dto.EventDecisionRequest;
import com.example.app.dto.AttendanceCheckInRequest;
import com.example.app.dto.AttendanceCheckInResponse;
import com.example.app.dto.OrganizerAttendanceResponse;
import com.example.app.dto.EventRegistrationResponse;
import com.example.app.dto.EventRequest;
import com.example.app.dto.EventResponse;
import com.example.app.dto.ParticipationReportRow;
import com.example.app.dto.StudentParticipationResponse;
import com.example.app.service.EventService;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
public class EventController {
    private final EventService service;

    public EventController(EventService service) {
        this.service = service;
    }

    @GetMapping("/events")
    public List<EventResponse> browse(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) LocalDate date,
            @RequestParam(required = false) String organizer) {
        return service.browse(keyword, category, date, organizer);
    }

    @PostMapping("/organizer/events")
    @PreAuthorize("hasRole('ORGANIZER')")
    public ResponseEntity<EventResponse> create(@Valid @RequestBody EventRequest request, Authentication auth) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(request, auth.getName()));
    }

    @GetMapping("/organizer/events")
    @PreAuthorize("hasRole('ORGANIZER')")
    public List<EventResponse> organizerEvents(Authentication auth) {
        return service.organizerEvents(auth.getName());
    }

    @PutMapping("/organizer/events/{eventId}")
    @PreAuthorize("hasRole('ORGANIZER')")
    public EventResponse updateEvent(
            @PathVariable Long eventId, @Valid @RequestBody EventRequest request, Authentication auth) {
        return service.updateEvent(eventId, request, auth.getName());
    }

    @GetMapping("/admin/events/pending")
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public List<EventResponse> pendingEvents() {
        return service.pendingEvents();
    }

    @PutMapping("/admin/events/{eventId}/decision")
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public EventResponse decide(@PathVariable Long eventId, @Valid @RequestBody EventDecisionRequest request) {
        return service.decide(eventId, request);
    }

    @DeleteMapping("/admin/events/{eventId}")
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public ResponseEntity<Void> archive(@PathVariable Long eventId) {
        service.archive(eventId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/student/registrations")
    @PreAuthorize("hasRole('STUDENT')")
    public List<EventRegistrationResponse> studentRegistrations(Authentication auth) {
        return service.studentRegistrations(auth.getName());
    }

    @GetMapping("/student/participation")
    @PreAuthorize("hasRole('STUDENT')")
    public StudentParticipationResponse studentParticipation(Authentication auth) {
        return service.studentParticipation(auth.getName());
    }

    @GetMapping("/admin/reports/participation")
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public List<ParticipationReportRow> adminParticipation(
            @RequestParam(required = false) String student,
            @RequestParam(required = false) String event,
            @RequestParam(required = false) String organizer,
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "'From' date must not be after 'To' date");
        }
        return service.adminParticipation(student, event, organizer, from, to);
    }

    @PostMapping("/organizer/events/{eventId}/attendance")
    @PreAuthorize("hasRole('ORGANIZER')")
    public AttendanceCheckInResponse checkIn(@PathVariable Long eventId,
            @Valid @RequestBody AttendanceCheckInRequest request, Authentication auth) {
        return service.checkIn(eventId, request.ticketCode(), auth.getName());
    }

    @GetMapping("/organizer/events/{eventId}/attendance")
    @PreAuthorize("hasRole('ORGANIZER')")
    public OrganizerAttendanceResponse organizerAttendance(@PathVariable Long eventId, Authentication auth) {
        return service.organizerAttendance(eventId, auth.getName());
    }

    @PostMapping("/student/events/{eventId}/registrations")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<EventRegistrationResponse> register(@PathVariable Long eventId, Authentication auth) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.register(eventId, auth.getName()));
    }

    @PostMapping("/student/events/{eventId}/registrations/ticket-email")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<Map<String, String>> emailTicket(@PathVariable Long eventId, Authentication auth) {
        service.emailTicket(eventId, auth.getName());
        return ResponseEntity.accepted().body(Map.of("message", "Your ticket is on its way to your email"));
    }

    @DeleteMapping("/student/events/{eventId}/registrations")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<Void> cancel(@PathVariable Long eventId, Authentication auth) {
        service.cancelRegistration(eventId, auth.getName());
        return ResponseEntity.noContent().build();
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, String>> handleStatus(ResponseStatusException ex) {
        return ResponseEntity.status(ex.getStatusCode())
                .body(Map.of("error", ex.getReason() == null ? "Request failed" : ex.getReason()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, String>> handleInvalid(MethodArgumentNotValidException ex) {
        String message = ex.getBindingResult().getFieldErrors().stream()
                .findFirst().map(error -> error.getDefaultMessage())
                .orElse("Invalid event details");
        return ResponseEntity.badRequest().body(Map.of("error", message));
    }
}

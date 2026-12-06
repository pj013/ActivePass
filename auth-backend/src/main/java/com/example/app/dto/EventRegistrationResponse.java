package com.example.app.dto;

import com.example.app.model.EventRegistration;
import java.time.LocalDateTime;

public record EventRegistrationResponse(
        Long id,
        Long eventId,
        String eventTitle,
        String eventLocation,
        LocalDateTime startAt,
        LocalDateTime endAt,
        String eventStatus,
        LocalDateTime registeredAt,
        String ticketCode,
        LocalDateTime attendedAt) {

    public static EventRegistrationResponse from(EventRegistration registration) {
        var event = registration.getEvent();
        return new EventRegistrationResponse(registration.getId(), event.getId(), event.getTitle(),
                event.getLocation(), event.getStartAt(), event.getEndAt(),
                event.getStatus().name(), registration.getRegisteredAt(), registration.getTicketCode(),
                registration.getAttendedAt());
    }
}

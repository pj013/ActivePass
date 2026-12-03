package com.example.app.dto;

import com.example.app.model.Event;
import com.example.app.model.EventStatus;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record EventResponse(
        Long id,
        String title,
        String description,
        String category,
        String location,
        LocalDateTime startAt,
        LocalDateTime endAt,
        int capacity,
        int registeredCount,
        BigDecimal activityCredits,
        String posterUrl,
        EventStatus status,
        String organizerName,
        LocalDateTime createdAt) {

    public static EventResponse from(Event event, int registeredCount) {
        return new EventResponse(event.getId(), event.getTitle(), event.getDescription(),
                event.getCategory(), event.getLocation(), event.getStartAt(), event.getEndAt(),
                event.getCapacity(), registeredCount, event.getActivityCredits(), event.getPosterUrl(),
                event.getStatus(), event.getOrganizer().getFullName(), event.getCreatedAt());
    }
}

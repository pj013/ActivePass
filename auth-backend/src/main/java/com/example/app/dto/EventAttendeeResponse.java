package com.example.app.dto;

import com.example.app.model.EventRegistration;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record EventAttendeeResponse(
        Long registrationId,
        String studentName,
        String studentEmail,
        LocalDateTime registeredAt,
        LocalDateTime attendedAt,
        BigDecimal creditsAwarded) {

    public static EventAttendeeResponse from(EventRegistration registration) {
        BigDecimal credits = registration.getAwardedCredits();
        if (credits == null && registration.getAttendedAt() != null) {
            credits = registration.getEvent().getActivityCredits();
        }
        return new EventAttendeeResponse(registration.getId(),
                registration.getStudent().getFullName(), registration.getStudent().getEmail(),
                registration.getRegisteredAt(), registration.getAttendedAt(), credits);
    }
}

package com.example.app.dto;

import com.example.app.model.EventRegistration;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record ParticipationReportRow(
        Long registrationId,
        String studentName,
        String studentEmail,
        Long eventId,
        String eventTitle,
        String organizerName,
        LocalDateTime eventStartAt,
        LocalDateTime registeredAt,
        LocalDateTime attendedAt,
        String status,
        BigDecimal creditsAwarded) {

    public static ParticipationReportRow from(EventRegistration registration) {
        var event = registration.getEvent();
        var student = registration.getStudent();
        boolean attended = registration.getAttendedAt() != null;
        BigDecimal credits = registration.getAwardedCredits();
        if (credits == null && attended) {
            credits = event.getActivityCredits();
        }
        return new ParticipationReportRow(registration.getId(), student.getFullName(), student.getEmail(),
                event.getId(), event.getTitle(), event.getOrganizer().getFullName(), event.getStartAt(),
                registration.getRegisteredAt(), registration.getAttendedAt(),
                attended ? "ATTENDED" : "REGISTERED", credits);
    }
}

package com.example.app.dto;

import com.example.app.model.EventRegistration;
import java.time.LocalDateTime;

public record AttendanceCheckInResponse(String studentName, String eventTitle, LocalDateTime attendedAt) {
    public static AttendanceCheckInResponse from(EventRegistration registration) {
        return new AttendanceCheckInResponse(registration.getStudent().getFullName(),
                registration.getEvent().getTitle(), registration.getAttendedAt());
    }
}

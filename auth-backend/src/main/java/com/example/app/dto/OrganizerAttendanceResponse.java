package com.example.app.dto;

import java.util.List;

public record OrganizerAttendanceResponse(EventResponse event, List<EventAttendeeResponse> attendees) {}

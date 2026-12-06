package com.example.app.service;

public final class GoogleCalendarEventIds {
    private GoogleCalendarEventIds() {}

    public static String forRegistration(Long registrationId) {
        return "activepass" + Long.toString(registrationId, 32);
    }
}

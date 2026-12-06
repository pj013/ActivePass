package com.example.app.model;

public enum CalendarSyncStatus {
    PENDING,
    PROCESSING,
    WAITING_FOR_CONNECTION,
    RETRY,
    COMPLETED,
    CANCELLED,
    FAILED
}

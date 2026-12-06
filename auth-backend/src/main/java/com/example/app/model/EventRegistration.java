package com.example.app.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "event_registrations",
        uniqueConstraints = @UniqueConstraint(columnNames = {"event_id", "student_id"}))
public class EventRegistration {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "event_id", nullable = false)
    private Event event;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false)
    private User student;

    @Column(unique = true, length = 36)
    private String ticketCode;

    private LocalDateTime attendedAt;

    @Column(precision = 6, scale = 2)
    private BigDecimal awardedCredits;

    @Column(length = 256)
    private String googleCalendarEventId;

    @Column(nullable = false, updatable = false)
    private LocalDateTime registeredAt;

    protected EventRegistration() {}

    public EventRegistration(Event event, User student) {
        this.event = event;
        this.student = student;
        this.ticketCode = UUID.randomUUID().toString();
        this.registeredAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Event getEvent() { return event; }
    public User getStudent() { return student; }
    public String getTicketCode() { return ticketCode; }
    public LocalDateTime getAttendedAt() { return attendedAt; }
    public BigDecimal getAwardedCredits() { return awardedCredits; }
    public String getGoogleCalendarEventId() { return googleCalendarEventId; }
    public LocalDateTime getRegisteredAt() { return registeredAt; }

    public boolean ensureTicketCode() {
        if (ticketCode != null) return false;
        ticketCode = UUID.randomUUID().toString();
        return true;
    }

    public void markAttended() {
        markAttended(event.getActivityCredits());
    }

    public void markAttended(BigDecimal credits) {
        if (attendedAt == null) {
            attendedAt = LocalDateTime.now();
            awardedCredits = credits;
        }
    }

    public void setGoogleCalendarEventId(String googleCalendarEventId) {
        this.googleCalendarEventId = googleCalendarEventId;
    }
}

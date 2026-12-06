package com.example.app.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "events")
public class Event {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 120)
    private String title;

    @Column(nullable = false, length = 2000)
    private String description;

    @Column(nullable = false, length = 80)
    private String category;

    @Column(nullable = false, length = 180)
    private String location;

    @Column(nullable = false)
    private LocalDateTime startAt;

    @Column(nullable = false)
    private LocalDateTime endAt;

    @Column(nullable = false)
    private int capacity;

    @Column(nullable = false, precision = 6, scale = 2)
    private BigDecimal activityCredits;

    @Column(length = 1000)
    private String posterUrl;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private EventStatus status;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "organizer_id", nullable = false)
    private User organizer;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    private LocalDateTime archivedAt;

    protected Event() {}

    public Event(String title, String description, String category, String location,
            LocalDateTime startAt, LocalDateTime endAt, int capacity, BigDecimal activityCredits,
            String posterUrl, User organizer) {
        this.title = title;
        this.description = description;
        this.category = category;
        this.location = location;
        this.startAt = startAt;
        this.endAt = endAt;
        this.capacity = capacity;
        this.activityCredits = activityCredits;
        this.posterUrl = posterUrl;
        this.organizer = organizer;
        this.status = EventStatus.PENDING_APPROVAL;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public String getTitle() { return title; }
    public String getDescription() { return description; }
    public String getCategory() { return category; }
    public String getLocation() { return location; }
    public LocalDateTime getStartAt() { return startAt; }
    public LocalDateTime getEndAt() { return endAt; }
    public int getCapacity() { return capacity; }
    public BigDecimal getActivityCredits() { return activityCredits; }
    public String getPosterUrl() { return posterUrl; }
    public EventStatus getStatus() { return status; }
    public User getOrganizer() { return organizer; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public boolean isArchived() { return archivedAt != null; }
    public void archive() { this.archivedAt = LocalDateTime.now(); }
    public void setStatus(EventStatus status) { this.status = status; }
    public void updateDetails(String title, String description, String category, String location,
            LocalDateTime startAt, LocalDateTime endAt, int capacity, BigDecimal activityCredits,
            String posterUrl) {
        this.title = title;
        this.description = description;
        this.category = category;
        this.location = location;
        this.startAt = startAt;
        this.endAt = endAt;
        this.capacity = capacity;
        this.activityCredits = activityCredits;
        this.posterUrl = posterUrl;
    }
}

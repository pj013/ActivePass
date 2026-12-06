package com.example.app.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDateTime;

@Entity
@Table(name = "google_calendar_connections",
        uniqueConstraints = @UniqueConstraint(columnNames = "user_id"))
public class GoogleCalendarConnection {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String encryptedRefreshToken;

    @Column(nullable = false)
    private LocalDateTime connectedAt;

    protected GoogleCalendarConnection() {}

    public GoogleCalendarConnection(User user, String encryptedRefreshToken) {
        this.user = user;
        this.encryptedRefreshToken = encryptedRefreshToken;
        this.connectedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public User getUser() { return user; }
    public String getEncryptedRefreshToken() { return encryptedRefreshToken; }
    public LocalDateTime getConnectedAt() { return connectedAt; }

    public void updateRefreshToken(String encryptedRefreshToken) {
        this.encryptedRefreshToken = encryptedRefreshToken;
        this.connectedAt = LocalDateTime.now();
    }
}

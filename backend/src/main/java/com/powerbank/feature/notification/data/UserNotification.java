package com.powerbank.feature.notification.data;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "notifications")
public class UserNotification {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "user_id", nullable = false)
    private Long userId;
    @Column(nullable = false, length = 150)
    private String title;
    @Column(nullable = false, length = 500)
    private String message;
    @Column(name = "is_read", nullable = false)
    private boolean read;
    @Column(name = "created_at", insertable = false, updatable = false)
    private Instant createdAt;
    protected UserNotification() {}
    public UserNotification(Long userId, String title, String message) {
        this.userId = userId; this.title = title; this.message = message;
    }
    public Long getId() { return id; }
    public Long getUserId() { return userId; }
    public String getTitle() { return title; }
    public String getMessage() { return message; }
    public boolean isRead() { return read; }
    public Instant getCreatedAt() { return createdAt; }
    public void markRead() { this.read = true; }
}

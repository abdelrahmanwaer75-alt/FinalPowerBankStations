package com.powerbank.feature.auth.data;

import jakarta.persistence.*;

import java.time.Instant;

/** One signed-in device. A JWT carries the session id, so revoking the row ends that device only. */
@Entity
@Table(name = "auth_sessions")
public class AuthSession {

    @Id
    @Column(length = 40, nullable = false)
    private String id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "last_seen_at", nullable = false)
    private Instant lastSeenAt;

    @Column(length = 60)
    private String ip;

    @Column(name = "user_agent", length = 255)
    private String userAgent;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    protected AuthSession() {}

    public AuthSession(String id, Long userId, String ip, String userAgent) {
        this.id = id;
        this.userId = userId;
        this.ip = ip;
        this.userAgent = userAgent == null ? null : userAgent.substring(0, Math.min(255, userAgent.length()));
        Instant now = Instant.now();
        this.createdAt = now;
        this.lastSeenAt = now;
    }

    public String getId() { return id; }
    public Long getUserId() { return userId; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getLastSeenAt() { return lastSeenAt; }
    public String getIp() { return ip; }
    public String getUserAgent() { return userAgent; }
    public Instant getRevokedAt() { return revokedAt; }

    public void touch() { this.lastSeenAt = Instant.now(); }
    public void revoke() { this.revokedAt = Instant.now(); }
    public boolean isActive() { return revokedAt == null; }
}

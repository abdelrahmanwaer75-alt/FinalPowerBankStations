package com.powerbank.feature.auth.presentation;

import java.time.Instant;

public record SessionResponse(String id, Instant createdAt, Instant lastSeenAt,
                              String ip, String userAgent, boolean active, boolean current) {}

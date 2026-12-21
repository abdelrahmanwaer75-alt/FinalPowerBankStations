package com.powerbank.feature.admin.presentation;
import java.time.Instant;
public record AuditLogResponse(Long id, Long actorId, String actorName, String action,
                               String entityType, String entityId, String result,
                               String ipAddress, String details, Instant createdAt) {}

package com.powerbank.feature.notification.presentation;
import java.time.Instant;
public record NotificationResponse(Long id, String title, String message, boolean read, Instant createdAt) {}

package com.powerbank.dto;
import java.time.Instant;
public record NotificationResponse(Long id, String title, String message, boolean read, Instant createdAt) {}

package com.powerbank.feature.maintenance.presentation;
import java.time.Instant;
public record MaintenanceResponse(Long id, String reference, Long stationId, String stationName,
        Long powerBankId, String powerBankSerial, String issueDescription, String priority,
        String status, Long assignedTo, String assigneeName, String latestNote, Instant createdAt) {}

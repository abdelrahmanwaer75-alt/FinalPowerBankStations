package com.powerbank.feature.maintenance.presentation;
import java.time.Instant;
public record MaintenanceResponse(Long id, String reference, Long stationId, String stationName,
        Long powerBankId, String powerBankSerial, String issueDescription, String priority,
        String status, Long assignedTo, String assigneeName, String latestNote, Instant createdAt,
        /** What the browser measured on the customer's photos; null when the ticket did not come from a complaint. */
        Double crackPercent, Integer crackRegions, Double crackLargestRegionPercent,
        Integer crackPhotos, Integer analysisWidth, String crackMethod) {}

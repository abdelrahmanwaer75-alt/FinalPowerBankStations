package com.powerbank.feature.complaint.presentation;

import java.time.Instant;

/** What the customer gets back after filing a crack complaint. */
public record ComplaintResponse(Long id, String reference, String priority, Long stationId,
        String stationName, Long powerBankId, String serialNumber, Instant createdAt) {}

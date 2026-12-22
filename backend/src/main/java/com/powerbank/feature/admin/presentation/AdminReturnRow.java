package com.powerbank.feature.admin.presentation;

import java.time.Instant;
import java.util.List;
import com.powerbank.feature.returnflow.presentation.ImageResponse;

public record AdminReturnRow(
        Long id, String reference, String status, Long rentalId, String powerBankSerial,
        String returnStation, Instant returnedAt, Integer durationMinutes, String finalCost, int photoCount,
        List<ImageResponse> images,
        /** What the browser measured on this return's photos; null when the check did not run. */
        Double crackPercent, Integer crackRegions,
        /** The worst complaint measured for the same PowerBank before this return, for a before/after read. */
        Double previousCrackPercent,
        /** What a rejected return took from the customer, and why; null while the return is open. */
        java.math.BigDecimal rejectionAmount, String rejectionReason
) {}

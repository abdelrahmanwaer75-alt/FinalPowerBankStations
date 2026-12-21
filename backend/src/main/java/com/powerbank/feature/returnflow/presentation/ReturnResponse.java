package com.powerbank.feature.returnflow.presentation;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record ReturnResponse(
        Long id,
        String reference,
        Long rentalId,
        String status,
        String returnStationName,
        /** The same station name in each language. */
        String returnStationNameAr,
        String returnStationNameEn,
        Instant returnedAt,
        Integer durationMinutes,
        BigDecimal finalCost,
        BigDecimal reservationFee,
        BigDecimal lateFee,
        List<ImageResponse> images
) {}

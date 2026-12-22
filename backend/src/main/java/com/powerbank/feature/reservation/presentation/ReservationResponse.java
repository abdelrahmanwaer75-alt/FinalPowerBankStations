package com.powerbank.feature.reservation.presentation;

import java.time.Instant;

public record ReservationResponse(
        Long id,
        String reference,
        String status,
        Long stationId,
        String stationName,
        /** The same station name in each language. */
        String stationNameAr,
        String stationNameEn,
        String stationAddress,
        String stationAddressAr,
        String stationAddressEn,
        String powerBankSerial,
        int durationMinutes,
        Instant expiresAt,
        /** What giving this hold up cost, and how much of it the wallet could not cover. */
        java.math.BigDecimal cancelFeeAmount,
        java.math.BigDecimal cancelFeeUnpaid
) {}

package com.powerbank.feature.rental.presentation;

import java.math.BigDecimal;
import java.time.Instant;

public record RentalResponse(
        Long id,
        String reference,
        String status,
        String pickupStationName,
        /** The same station name in each language, so the site can show the one it is in. */
        String pickupStationNameAr,
        String pickupStationNameEn,
        /** Needed to rebuild the label URL the staff scanner reads. */
        Long pickupStationId,
        String powerBankSerial,
        String planName,
        BigDecimal pricePerMinute,
        /** What the wallet charges: the hourly price from the settings, the price a customer sees. */
        BigDecimal hourlyPrice,
        Instant startTime,
        Instant endTime,
        long elapsedMinutes,
        BigDecimal cost,
        boolean costIsFinal,
        BigDecimal rentalCost,
        BigDecimal reservationFee,
        BigDecimal lateFee,
        /** The return record for this rental, when one exists, so the history can show its status. */
        Long returnId,
        String returnStatus,
        /** When the bought hours run out: the countdown reads this, not the return time. */
        Instant plannedEndTime,
        /** The hours that were paid for, so the return page can show what comes back unused. */
        Integer plannedMinutes,
        /** Minutes past the booked end, counting up while the PowerBank is still out. */
        Long lateMinutes,
        /** Whole late hours the server has already taken from the wallet. */
        Integer lateHoursCharged
) {}

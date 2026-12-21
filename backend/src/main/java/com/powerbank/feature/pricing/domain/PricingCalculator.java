package com.powerbank.feature.pricing.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Cost = base fee + price per billable minute after the free period, capped at the daily maximum.
 * The reservation fee is charged once when the rental starts, and the late fee
 * once when a device comes back after the time it was booked for.
 */
public final class PricingCalculator {
    private PricingCalculator() {}

    public static BigDecimal cost(BigDecimal baseFee, BigDecimal pricePerMinute, BigDecimal dailyMaxFee,
                                  int freeMinutes, long minutes) {
        long billable = Math.max(0, minutes - freeMinutes);
        BigDecimal cost = baseFee.add(pricePerMinute.multiply(BigDecimal.valueOf(billable)));
        if (dailyMaxFee != null && cost.compareTo(dailyMaxFee) > 0) {
            cost = dailyMaxFee;
        }
        return cost.setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * Late means the device came back after the booked minutes plus the plan's
     * own free allowance. The plan stores one flat late fee, so it is charged
     * once, not per minute or per hour.
     */
    public static BigDecimal lateFee(BigDecimal lateFee, Integer bookedMinutes, int freeMinutes, long actualMinutes) {
        if (lateFee == null || lateFee.signum() == 0 || bookedMinutes == null || bookedMinutes <= 0) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        long allowance = (long) bookedMinutes + Math.max(0, freeMinutes);
        return actualMinutes > allowance ? lateFee.setScale(2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    }

    public static BigDecimal money(BigDecimal value) {
        return value == null ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
                : value.setScale(2, RoundingMode.HALF_UP);
    }
}

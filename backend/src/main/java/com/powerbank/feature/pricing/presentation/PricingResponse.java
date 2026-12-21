package com.powerbank.feature.pricing.presentation;

import java.math.BigDecimal;

/**
 * The price a customer is shown. hourlyPrice, reserveFee and lateFeePerHour come from the
 * wallet settings, which is what the wallet charges; the per-minute fields belong to the
 * old plan and are kept only so an older page does not break.
 */
public record PricingResponse(
        Integer id,
        String name,
        BigDecimal baseFee,
        BigDecimal pricePerMinute,
        BigDecimal dailyMaxFee,
        int freeMinutes,
        BigDecimal lateFee,
        BigDecimal reservationFee,
        boolean active,
        BigDecimal hourlyPrice,
        BigDecimal reserveFee,
        BigDecimal lateFeePerHour,
        /** The share of unused prepaid hours the shop keeps when a rental comes back early. */
        BigDecimal earlyReturnFeePercent
) {}

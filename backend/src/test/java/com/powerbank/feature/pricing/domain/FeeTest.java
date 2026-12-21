package com.powerbank.feature.pricing.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The reservation fee is charged once; the late fee only when a device is overdue. */
class FeeTest {

    private static final BigDecimal LATE = new BigDecimal("15.00");

    @Test
    void noLateFeeInsideTheBookedWindow() {
        assertEquals(new BigDecimal("0.00"),
                PricingCalculator.lateFee(LATE, 60, 10, 60));
    }

    @Test
    void noLateFeeInsideTheFreeAllowance() {
        assertEquals(new BigDecimal("0.00"),
                PricingCalculator.lateFee(LATE, 60, 10, 70));
    }

    @Test
    void lateFeeChargedOncePastTheAllowance() {
        assertEquals(new BigDecimal("15.00"),
                PricingCalculator.lateFee(LATE, 60, 10, 71));
        assertEquals(new BigDecimal("15.00"),
                PricingCalculator.lateFee(LATE, 60, 10, 600));
    }

    @Test
    void noLateFeeWithoutABooking() {
        assertEquals(new BigDecimal("0.00"),
                PricingCalculator.lateFee(LATE, null, 10, 500));
    }

    @Test
    void rentalCostKeepsTheDailyCap() {
        assertEquals(new BigDecimal("40.00"), PricingCalculator.cost(
                new BigDecimal("5.00"), new BigDecimal("0.50"), new BigDecimal("40.00"), 10, 600));
    }
}

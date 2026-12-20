package com.powerbank.service;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Locks the money arithmetic as it behaves today, so a refactor cannot move a
 * price quietly. Every expected value here was produced by the code before the
 * refactor started (20 December 2026).
 */
class FeeCharacterizationTest {

    private static BigDecimal d(String v) {
        return new BigDecimal(v);
    }

    @Test
    void perMinuteCostStopsAtTheDailyMaximum() {
        assertEquals(d("40.00"), PricingCalculator.cost(d("5.00"), d("0.50"), d("40.00"), 10, 600));
    }

    @Test
    void perMinuteCostWithoutADailyMaximum() {
        assertEquals(d("0.00"), PricingCalculator.cost(d("0"), d("1.00"), null, 30, 0));
        assertEquals(d("30.50"), PricingCalculator.cost(d("3.00"), d("0.25"), d("100.00"), 10, 120));
    }

    @Test
    void lateFeeIsFlatAndOnlyPastTheAllowance() {
        assertEquals(d("15.00"), PricingCalculator.lateFee(d("15.00"), 60, 10, 120));
        assertEquals(d("15.00"), PricingCalculator.lateFee(d("15.00"), 60, 10, 600));
        assertEquals(d("0.00"), PricingCalculator.lateFee(d("15.00"), 60, 30, 0));
        assertEquals(d("0.00"), PricingCalculator.lateFee(d("15.00"), 60, 10, 70));
        assertEquals(d("0.00"), PricingCalculator.lateFee(d("15.00"), null, 10, 500));
        assertEquals(d("0.00"), PricingCalculator.lateFee(d("0.00"), 60, 10, 500));
    }

    @Test
    void billableHoursRoundUp() {
        assertEquals(0, WalletService.billableHours(0));
        assertEquals(1, WalletService.billableHours(1));
        assertEquals(1, WalletService.billableHours(60));
        assertEquals(2, WalletService.billableHours(61));
        assertEquals(3, WalletService.billableHours(180));
        assertEquals(10, WalletService.billableHours(600));
    }

    @Test
    void moneyRoundsHalfUpToTwoPlaces() {
        assertEquals(d("0.00"), PricingCalculator.money(null));
        assertEquals(d("12.35"), PricingCalculator.money(d("12.345")));
        assertEquals(d("2.68"), PricingCalculator.money(d("2.675")));
        assertEquals(d("0.00"), WalletService.money(null));
    }
}

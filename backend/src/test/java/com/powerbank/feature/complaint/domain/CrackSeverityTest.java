package com.powerbank.feature.complaint.domain;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The priority a complaint gets is only a triage hint, but it decides what a
 * person looks at first, so the thresholds have to behave exactly as documented.
 */
class CrackSeverityTest {

    @Test
    void almostNothingFoundIsLow() {
        assertEquals(CrackSeverity.LOW, CrackSeverity.of(0.0, 0.0, 0));
        assertEquals(CrackSeverity.LOW, CrackSeverity.of(0.4, 0.1, 2));
    }

    @Test
    void noiseAboveTheFloorIsMedium() {
        assertEquals(CrackSeverity.MEDIUM, CrackSeverity.of(0.6, 0.1, 1));
        assertEquals(CrackSeverity.MEDIUM, CrackSeverity.of(0.5, 0.1, 1));
    }

    @Test
    void severalRegionsAreMediumEvenWithALowPercentage() {
        assertEquals(CrackSeverity.MEDIUM, CrackSeverity.of(0.1, 0.1, 3));
        assertEquals(CrackSeverity.LOW, CrackSeverity.of(0.1, 0.1, 2));
    }

    @Test
    void aLargeShareOfThePhotoIsHigh() {
        assertEquals(CrackSeverity.HIGH, CrackSeverity.of(2.0, 0.1, 1));
        assertEquals(CrackSeverity.HIGH, CrackSeverity.of(12.5, 4.0, 40));
    }

    @Test
    void oneLargeRegionIsHighOnItsOwn() {
        assertEquals(CrackSeverity.HIGH, CrackSeverity.of(0.3, 0.5, 1));
        assertEquals(CrackSeverity.MEDIUM, CrackSeverity.of(0.6, 0.49, 1));
    }
}

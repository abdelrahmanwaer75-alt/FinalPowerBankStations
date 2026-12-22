package com.powerbank.feature.complaint.domain;

/**
 * Turns the numbers the browser already measures into a repair priority.
 *
 * The measurement comes from the CSE281 crack pipeline (Baseline 1, a fixed
 * inverse threshold at 127) and is only a hint: strong light, deep shadow and a
 * dark background all move it. So the rules below are deliberately generous and
 * easy to explain to staff, and a person still looks at the photos.
 *
 * <ul>
 *   <li>HIGH: a large share of the photo reads as crack (2% or more), or one
 *       single region covers 0.5% of it, which is what a real crack looks like
 *       rather than scattered dark texture.</li>
 *   <li>MEDIUM: anything above the noise floor, or three or more separate
 *       regions.</li>
 *   <li>LOW: almost nothing found.</li>
 * </ul>
 */
public final class CrackSeverity {

    /** Percent of the analysed photo above which the damage is treated as serious. */
    public static final double HIGH_PERCENT = 2.0;
    /** Percent of the analysed photo a single region must cover to count as serious on its own. */
    public static final double HIGH_REGION_PERCENT = 0.5;
    /** Percent of the analysed photo that stops counting as camera noise. */
    public static final double MEDIUM_PERCENT = 0.5;
    /** Number of separate regions that makes a photo worth a look on its own. */
    public static final int MEDIUM_REGIONS = 3;

    public static final String LOW = "LOW";
    public static final String MEDIUM = "MEDIUM";
    public static final String HIGH = "HIGH";

    private CrackSeverity() {}

    /**
     * @param crackPercent percent of the analysed photo marked as crack (the worst photo of the set)
     * @param largestRegionPercent percent of the analysed photo covered by its single largest region
     * @param regionCount number of connected regions in that same photo
     */
    public static String of(double crackPercent, double largestRegionPercent, int regionCount) {
        if (crackPercent >= HIGH_PERCENT || largestRegionPercent >= HIGH_REGION_PERCENT) return HIGH;
        if (crackPercent >= MEDIUM_PERCENT || regionCount >= MEDIUM_REGIONS) return MEDIUM;
        return LOW;
    }
}

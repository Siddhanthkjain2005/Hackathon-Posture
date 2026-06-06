package com.fitsense.rehabcoach.domain.models

/**
 * Represents the detected fatigue level of a patient during a rehabilitation session.
 *
 * Fatigue detection is critical for preventing overexertion and injury during
 * rehabilitation exercises. The level is determined by comparing recent rep
 * quality and duration against baseline performance from the beginning of the
 * session.
 *
 * @property displayName Human-readable label for UI display.
 * @property severity Numeric severity value (0–3) for comparison and thresholding.
 * @property colorHex Hex color code for UI representation.
 * @property shouldSuggestRest Whether the system should proactively suggest rest.
 */
enum class FatigueLevel(
    val displayName: String,
    val severity: Int,
    val colorHex: String,
    val shouldSuggestRest: Boolean
) {
    /**
     * No detectable fatigue. Patient performance is consistent with baseline.
     */
    NONE(
        displayName = "Fresh",
        severity = 0,
        colorHex = "#4CAF50",
        shouldSuggestRest = false
    ),

    /**
     * Mild fatigue detected. Slight decrease in rep quality or increase in
     * rep duration (5–15% degradation from baseline).
     */
    MILD(
        displayName = "Mild Fatigue",
        severity = 1,
        colorHex = "#FFC107",
        shouldSuggestRest = false
    ),

    /**
     * Moderate fatigue detected. Noticeable decrease in rep quality or increase
     * in rep duration (15–30% degradation from baseline). Consider suggesting rest.
     */
    MODERATE(
        displayName = "Moderate Fatigue",
        severity = 2,
        colorHex = "#FF9800",
        shouldSuggestRest = true
    ),

    /**
     * High fatigue detected. Significant performance degradation (>30% from
     * baseline). Risk of injury increases. Rest should be strongly recommended.
     */
    HIGH(
        displayName = "High Fatigue",
        severity = 3,
        colorHex = "#F44336",
        shouldSuggestRest = true
    );

    /**
     * Returns true if this fatigue level is at or above the given threshold.
     */
    fun isAtLeast(threshold: FatigueLevel): Boolean = severity >= threshold.severity

    /**
     * Returns true if fatigue is in a concerning range (MODERATE or HIGH).
     */
    fun isConcerning(): Boolean = severity >= MODERATE.severity

    companion object {
        /**
         * Returns the [FatigueLevel] corresponding to the given severity value.
         *
         * @param severity The severity value (0–3).
         * @return The matching [FatigueLevel], or [NONE] for invalid values.
         */
        fun fromSeverity(severity: Int): FatigueLevel =
            entries.find { it.severity == severity } ?: NONE

        /**
         * Determines fatigue level based on quality drop percentage.
         *
         * @param qualityDropPercent The percentage drop in rep quality from baseline.
         * @return The corresponding [FatigueLevel].
         */
        fun fromQualityDrop(qualityDropPercent: Float): FatigueLevel = when {
            qualityDropPercent > 30f -> HIGH
            qualityDropPercent > 15f -> MODERATE
            qualityDropPercent > 5f -> MILD
            else -> NONE
        }
    }
}

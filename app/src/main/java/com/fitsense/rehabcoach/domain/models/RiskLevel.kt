package com.fitsense.rehabcoach.domain.models

/**
 * Represents the overall injury risk level detected during exercise.
 *
 * Risk assessment is a core safety feature of the rehabilitation coaching
 * system. When elevated risk is detected, the system provides immediate
 * corrective feedback and may suggest stopping the exercise.
 *
 * @property displayName Human-readable label for UI display.
 * @property severity Numeric severity for comparison (0 = lowest risk).
 * @property colorHex Hex color string for UI rendering.
 */
enum class RiskLevel(
    val displayName: String,
    val severity: Int,
    val colorHex: String
) {
    /** No significant injury risk detected. Safe to continue exercise. */
    LOW(displayName = "Low Risk", severity = 0, colorHex = "#4CAF50"),

    /** Some concerning movement patterns detected. Provide corrective cues. */
    MEDIUM(displayName = "Medium Risk", severity = 1, colorHex = "#FF9800"),

    /** Dangerous movement patterns detected. Immediate intervention recommended. */
    HIGH(displayName = "High Risk", severity = 2, colorHex = "#F44336");

    /**
     * Returns true if this risk level warrants immediate feedback to the user.
     */
    fun requiresImmediateFeedback(): Boolean = this != LOW

    companion object {
        /**
         * Calculates the overall risk level from a count of active risk flags.
         *
         * @param flagCount Number of active risk indicators.
         * @return The corresponding [RiskLevel].
         */
        fun fromFlagCount(flagCount: Int): RiskLevel = when {
            flagCount >= 3 -> HIGH
            flagCount >= 1 -> MEDIUM
            else -> LOW
        }
    }
}

/**
 * Comprehensive injury risk assessment containing individual risk indicators
 * for different body regions and movement patterns.
 *
 * Each boolean flag represents a specific biomechanical risk factor that
 * can be detected through keypoint analysis. The [overallRisk] is computed
 * from the combination of individual flags.
 *
 * @property kneeValgus True if the knee is collapsing inward (medial to ankle)
 *                      during weight-bearing exercises like squats. This is a
 *                      common ACL injury risk factor.
 * @property excessiveForwardLean True if the torso is leaning too far forward
 *                                during squats or lunges, indicating potential
 *                                lower back strain.
 * @property shoulderInstability True if excessive vertical oscillation of the
 *                               shoulder joint is detected during arm exercises,
 *                               indicating rotator cuff stress.
 * @property asymmetricLoading True if there is a significant difference (>15%)
 *                             between left and right side joint angles, indicating
 *                             compensatory movement patterns.
 * @property jointOverload True if any joint angle exceeds its safe anatomical
 *                         range, risking hyperextension or hyperflexion injury.
 * @property overallRisk The computed overall risk level based on the combination
 *                       of all individual risk flags.
 * @property timestamp Timestamp (ms since epoch) when this assessment was generated.
 * @property details Optional list of human-readable descriptions of detected risks.
 */
data class RiskAssessment(
    val kneeValgus: Boolean = false,
    val excessiveForwardLean: Boolean = false,
    val shoulderInstability: Boolean = false,
    val asymmetricLoading: Boolean = false,
    val jointOverload: Boolean = false,
    val overallRisk: RiskLevel = RiskLevel.LOW,
    val timestamp: Long = System.currentTimeMillis(),
    val details: List<String> = emptyList()
) {
    /**
     * Returns the total number of active risk flags.
     */
    val activeFlagCount: Int
        get() = listOf(
            kneeValgus,
            excessiveForwardLean,
            shoulderInstability,
            asymmetricLoading,
            jointOverload
        ).count { it }

    /**
     * Returns true if any risk flag is active.
     */
    val hasAnyRisk: Boolean
        get() = activeFlagCount > 0

    /**
     * Returns a list of all active risk flag names for logging/display.
     */
    val activeFlags: List<String>
        get() = buildList {
            if (kneeValgus) add("Knee Valgus")
            if (excessiveForwardLean) add("Excessive Forward Lean")
            if (shoulderInstability) add("Shoulder Instability")
            if (asymmetricLoading) add("Asymmetric Loading")
            if (jointOverload) add("Joint Overload")
        }

    companion object {
        /**
         * Creates a safe (no-risk) assessment, used as a default or initial state.
         */
        fun safe(): RiskAssessment = RiskAssessment()

        /**
         * Builds a [RiskAssessment] from individual flags and auto-computes
         * the [overallRisk] level.
         */
        fun fromFlags(
            kneeValgus: Boolean = false,
            excessiveForwardLean: Boolean = false,
            shoulderInstability: Boolean = false,
            asymmetricLoading: Boolean = false,
            jointOverload: Boolean = false,
            details: List<String> = emptyList()
        ): RiskAssessment {
            val flagCount = listOf(
                kneeValgus, excessiveForwardLean, shoulderInstability,
                asymmetricLoading, jointOverload
            ).count { it }
            return RiskAssessment(
                kneeValgus = kneeValgus,
                excessiveForwardLean = excessiveForwardLean,
                shoulderInstability = shoulderInstability,
                asymmetricLoading = asymmetricLoading,
                jointOverload = jointOverload,
                overallRisk = RiskLevel.fromFlagCount(flagCount),
                details = details
            )
        }
    }
}

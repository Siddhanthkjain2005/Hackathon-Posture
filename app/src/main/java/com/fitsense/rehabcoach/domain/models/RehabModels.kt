package com.fitsense.rehabcoach.domain.models

/**
 * State of a repetition in the state machine.
 */
enum class RepState { IDLE, UP, DOWN }

/**
 * Event emitted when a rep is completed.
 */
data class RepEvent(
    val repNumber: Int,
    val isGoodRep: Boolean,
    val quality: Float,
    val durationMs: Long,
    val minAngle: Float,
    val maxAngle: Float,
    val leftAngle: Float? = null,
    val rightAngle: Float? = null,
    val feedback: String = ""
)

/**
 * Multi-dimensional rehabilitation score (0-100 each).
 */
data class RehabScore(
    val postureScore: Float = 0f,
    val movementScore: Float = 0f,
    val stabilityScore: Float = 0f,
    val romScore: Float = 0f,
    val consistencyScore: Float = 0f,
    val symmetryScore: Float = 0f
) {
    /** Weighted final score: 25% posture, 20% movement, 15% stability, 20% ROM, 10% consistency, 10% symmetry */
    val finalScore: Float
        get() = (0.25f * postureScore + 0.20f * movementScore +
                 0.15f * stabilityScore + 0.20f * romScore +
                 0.10f * consistencyScore + 0.10f * symmetryScore)
                .coerceIn(0f, 100f)

    /** Human-readable grade based on final score */
    val grade: String
        get() = when {
            finalScore >= 90 -> "Excellent"
            finalScore >= 75 -> "Good"
            finalScore >= 60 -> "Fair"
            finalScore >= 40 -> "Needs Improvement"
            else -> "Poor"
        }
}

/**
 * Symmetry comparison report between left and right sides.
 */
data class SymmetryReport(
    val armSymmetryPercent: Float = 100f,
    val legSymmetryPercent: Float = 100f,
    val weakSide: Side = Side.BALANCED,
    val compensationPatterns: List<String> = emptyList()
) {
    enum class Side { LEFT, RIGHT, BALANCED }

    val overallSymmetry: Float
        get() = (armSymmetryPercent + legSymmetryPercent) / 2f
}

/**
 * Feedback message from the coaching engine.
 */
data class FeedbackMessage(
    val message: String,
    val severity: Severity = Severity.INFO,
    val jointType: JointType? = null,
    val timestamp: Long = System.currentTimeMillis()
) {
    enum class Severity { INFO, WARNING, CRITICAL }
}

/**
 * Complete session data for a single exercise session.
 */
data class SessionData(
    val exerciseType: ExerciseType,
    val totalReps: Int = 0,
    val goodReps: Int = 0,
    val rehabScore: RehabScore = RehabScore(),
    val riskAssessment: RiskAssessment = RiskAssessment(),
    val fatigueLevel: FatigueLevel = FatigueLevel.NONE,
    val symmetryReport: SymmetryReport = SymmetryReport(),
    val startTime: Long = System.currentTimeMillis(),
    val endTime: Long? = null,
    val avgRepTimeMs: Long = 0,
    val runtime: String = "NPU",
    val avgLatencyMs: Float = 0f,
    val avgFps: Float = 0f
)

/**
 * Joint angle measurement at a point in time.
 */
data class JointAngle(
    val jointType: JointType,
    val angle: Float,
    val isWithinSafeRange: Boolean,
    val timestamp: Long = System.currentTimeMillis()
)

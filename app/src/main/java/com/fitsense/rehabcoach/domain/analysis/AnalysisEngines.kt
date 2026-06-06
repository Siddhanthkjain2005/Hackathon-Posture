package com.fitsense.rehabcoach.domain.analysis

import com.fitsense.rehabcoach.domain.models.*
import kotlin.math.*

/**
 * Classifies the current exercise based on keypoint angles.
 * Uses rule-based pattern matching with 3-frame smoothing.
 */
class ExerciseClassifier {
    private val recentClassifications = mutableListOf<ExerciseType?>()
    private val smoothingWindow = 5

    fun classify(keypoints: List<Keypoint>, angles: Map<JointType, Float>): ExerciseType? {
        if (keypoints.size < 17) return null

        val leftKnee = angles[JointType.LEFT_KNEE] ?: 180f
        val rightKnee = angles[JointType.RIGHT_KNEE] ?: 180f
        val leftElbow = angles[JointType.LEFT_ELBOW] ?: 180f
        val leftShoulder = angles[JointType.LEFT_SHOULDER_ABDUCTION] ?: 0f
        val leftHip = angles[JointType.LEFT_HIP] ?: 180f

        // Check if person is roughly upright vs horizontal
        val shoulderY = keypoints[5].y
        val hipY = keypoints[11].y

        val raw: ExerciseType? = when {
            // Squat: both knees bent, symmetric
            leftKnee < 140f && rightKnee < 140f && abs(leftKnee - rightKnee) < 30f ->
                ExerciseType.SQUAT
            // Lunge: asymmetric knee bend
            (leftKnee < 120f && rightKnee > 140f) || (rightKnee < 120f && leftKnee > 140f) ->
                ExerciseType.LUNGE
            // Push-up: shoulders below hips (inverted), elbows bent
            shoulderY > hipY && leftElbow < 150f ->
                ExerciseType.PUSHUP
            // Shoulder Raise: shoulder abduction > 45°
            leftShoulder > 45f ->
                ExerciseType.SHOULDER_RAISE
            // Bicep Curl: elbow angle actively changing (< 120°)
            leftElbow < 120f && leftShoulder < 30f ->
                ExerciseType.BICEP_CURL
            // Knee Raise: hip flexion
            leftHip < 120f && leftKnee > 140f ->
                ExerciseType.KNEE_RAISE
            else -> null
        }

        // Smoothing: require majority vote over last N frames
        recentClassifications.add(raw)
        if (recentClassifications.size > smoothingWindow) {
            recentClassifications.removeAt(0)
        }
        return recentClassifications
            .filterNotNull()
            .groupBy { it }
            .maxByOrNull { it.value.size }
            ?.key
    }

    fun reset() = recentClassifications.clear()
}

/**
 * 6-dimensional rehabilitation quality scorer.
 * Enhanced from exercise_checker2.py composite scoring (60% ROM + 40% speed).
 */
class RehabScorer {
    private val repScores = mutableListOf<Float>()
    private val angleHistory = mutableListOf<Map<JointType, Float>>()
    private val keypointHistory = mutableListOf<List<Keypoint>>()

    fun addFrame(angles: Map<JointType, Float>, keypoints: List<Keypoint>) {
        angleHistory.add(angles)
        keypointHistory.add(keypoints)
        // Keep only last 300 frames (~10 seconds at 30fps)
        if (angleHistory.size > 300) angleHistory.removeAt(0)
        if (keypointHistory.size > 300) keypointHistory.removeAt(0)
    }

    fun onRepCompleted(repEvent: RepEvent) {
        repScores.add(repEvent.quality)
    }

    fun calculateScore(exercise: ExerciseType, symmetryReport: SymmetryReport): RehabScore {
        return RehabScore(
            postureScore = calculatePostureScore(exercise),
            movementScore = calculateMovementScore(),
            stabilityScore = calculateStabilityScore(),
            romScore = calculateRomScore(),
            consistencyScore = calculateConsistencyScore(),
            symmetryScore = symmetryReport.overallSymmetry
        )
    }

    /** Compare joint angles to ideal alignment */
    private fun calculatePostureScore(exercise: ExerciseType): Float {
        if (angleHistory.isEmpty()) return 50f
        val recent = angleHistory.takeLast(30)
        var totalScore = 0f
        var count = 0

        for (frame in recent) {
            val primary = frame[exercise.primaryJoint] ?: continue
            // Score based on how well the angle stays within safe range
            val safe = primary.coerceIn(exercise.safeAngleMin, exercise.safeAngleMax)
            val deviation = abs(primary - safe)
            totalScore += max(0f, 100f - deviation * 2f)
            count++
        }
        return if (count > 0) (totalScore / count).coerceIn(0f, 100f) else 50f
    }

    /** Movement smoothness — lower jerk = higher score */
    private fun calculateMovementScore(): Float {
        if (angleHistory.size < 3) return 50f
        val recent = angleHistory.takeLast(60)
        val angles = recent.mapNotNull { it.values.firstOrNull() }
        if (angles.size < 3) return 50f

        // Calculate jerk (rate of change of acceleration)
        var totalJerk = 0f
        for (i in 2 until angles.size) {
            val accel1 = angles[i - 1] - angles[i - 2]
            val accel2 = angles[i] - angles[i - 1]
            totalJerk += abs(accel2 - accel1)
        }
        val avgJerk = totalJerk / (angles.size - 2)
        // Lower jerk = smoother movement = higher score
        return max(0f, 100f - avgJerk * 5f).coerceIn(0f, 100f)
    }

    /**
     * Joint position stability — ported from exercise_checker.py elbow stability check.
     * Measures frame-to-frame position variance of key joints.
     */
    private fun calculateStabilityScore(): Float {
        if (keypointHistory.size < 10) return 50f
        val recent = keypointHistory.takeLast(30)

        // Track elbow position stability (from exercise_checker.py)
        var totalMovement = 0f
        var count = 0
        for (i in 1 until recent.size) {
            if (recent[i].size < 17 || recent[i - 1].size < 17) continue
            // Left elbow (index 7) movement
            val dx = recent[i][7].x - recent[i - 1][7].x
            val dy = recent[i][7].y - recent[i - 1][7].y
            totalMovement += sqrt(dx * dx + dy * dy)
            count++
        }
        if (count == 0) return 50f
        val avgMovement = totalMovement / count
        // Normalize: 0.01 = very stable, 0.1 = very unstable
        return max(0f, 100f - avgMovement * 1000f).coerceIn(0f, 100f)
    }

    /** Average ROM quality across all completed reps */
    private fun calculateRomScore(): Float {
        if (repScores.isEmpty()) return 50f
        return repScores.average().toFloat().coerceIn(0f, 100f)
    }

    /** Consistency: inverse of standard deviation of rep scores */
    private fun calculateConsistencyScore(): Float {
        if (repScores.size < 2) return 50f
        val mean = repScores.average()
        val variance = repScores.map { (it - mean).pow(2) }.average()
        val stdDev = sqrt(variance).toFloat()
        // Lower std dev = more consistent = higher score
        return max(0f, 100f - stdDev * 3f).coerceIn(0f, 100f)
    }

    fun reset() {
        repScores.clear()
        angleHistory.clear()
        keypointHistory.clear()
    }
}

/**
 * Bilateral symmetry analyzer — compares left vs right side.
 * NEW feature not present in original codebase (which only tracked LEFT side).
 */
class SymmetryAnalyzer {

    fun analyze(angles: Map<JointType, Float>): SymmetryReport {
        val leftElbow = angles[JointType.LEFT_ELBOW]
        val rightElbow = angles[JointType.RIGHT_ELBOW]
        val leftShoulder = angles[JointType.LEFT_SHOULDER]
        val rightShoulder = angles[JointType.RIGHT_SHOULDER]
        val leftKnee = angles[JointType.LEFT_KNEE]
        val rightKnee = angles[JointType.RIGHT_KNEE]
        val leftHip = angles[JointType.LEFT_HIP]
        val rightHip = angles[JointType.RIGHT_HIP]

        val armSymmetry = calculatePairSymmetry(
            listOfNotNull(leftElbow, leftShoulder),
            listOfNotNull(rightElbow, rightShoulder)
        )
        val legSymmetry = calculatePairSymmetry(
            listOfNotNull(leftKnee, leftHip),
            listOfNotNull(rightKnee, rightHip)
        )

        val weakSide = detectWeakSide(angles)
        val patterns = detectCompensation(angles)

        return SymmetryReport(armSymmetry, legSymmetry, weakSide, patterns)
    }

    private fun calculatePairSymmetry(left: List<Float>, right: List<Float>): Float {
        if (left.isEmpty() || right.isEmpty()) return 100f
        val minSize = min(left.size, right.size)
        var totalDiff = 0f
        for (i in 0 until minSize) {
            val maxAngle = max(left[i], right[i]).coerceAtLeast(1f)
            totalDiff += abs(left[i] - right[i]) / maxAngle
        }
        val avgDiff = totalDiff / minSize
        return max(0f, 100f - avgDiff * 100f).coerceIn(0f, 100f)
    }

    private fun detectWeakSide(angles: Map<JointType, Float>): SymmetryReport.Side {
        val leftTotal = listOfNotNull(
            angles[JointType.LEFT_ELBOW], angles[JointType.LEFT_KNEE]
        ).sum()
        val rightTotal = listOfNotNull(
            angles[JointType.RIGHT_ELBOW], angles[JointType.RIGHT_KNEE]
        ).sum()
        val diff = abs(leftTotal - rightTotal)
        return when {
            diff < 10f -> SymmetryReport.Side.BALANCED
            leftTotal < rightTotal -> SymmetryReport.Side.LEFT
            else -> SymmetryReport.Side.RIGHT
        }
    }

    private fun detectCompensation(angles: Map<JointType, Float>): List<String> {
        val patterns = mutableListOf<String>()
        val leftShoulder = angles[JointType.LEFT_SHOULDER] ?: return patterns
        val rightShoulder = angles[JointType.RIGHT_SHOULDER] ?: return patterns
        if (abs(leftShoulder - rightShoulder) > 15f) {
            patterns.add("Shoulder tilt compensation detected")
        }
        val leftHip = angles[JointType.LEFT_HIP] ?: return patterns
        val rightHip = angles[JointType.RIGHT_HIP] ?: return patterns
        if (abs(leftHip - rightHip) > 15f) {
            patterns.add("Hip shift compensation detected")
        }
        return patterns
    }
}

/**
 * Injury risk detection based on biomechanical analysis.
 * Detects dangerous movement patterns.
 */
class RiskDetector {

    fun assess(
        keypoints: List<Keypoint>,
        angles: Map<JointType, Float>,
        exercise: ExerciseType
    ): RiskAssessment {
        if (keypoints.size < 17) return RiskAssessment()

        val kneeValgus = detectKneeValgus(keypoints, exercise)
        val forwardLean = detectForwardLean(keypoints, exercise)
        val shoulderInstability = detectShoulderInstability(angles, exercise)
        val asymmetric = detectAsymmetricLoading(angles)
        val overload = detectJointOverload(angles, exercise)

        val riskCount = listOf(kneeValgus, forwardLean, shoulderInstability, asymmetric, overload).count { it }
        val overall = when {
            riskCount >= 3 || overload -> RiskLevel.HIGH
            riskCount >= 1 -> RiskLevel.MEDIUM
            else -> RiskLevel.LOW
        }

        return RiskAssessment(kneeValgus, forwardLean, shoulderInstability, asymmetric, overload, overall)
    }

    /** Knee caving inward during squat — knee X inside ankle X */
    private fun detectKneeValgus(keypoints: List<Keypoint>, exercise: ExerciseType): Boolean {
        if (exercise != ExerciseType.SQUAT && exercise != ExerciseType.LUNGE) return false
        val leftKnee = keypoints[13]
        val leftAnkle = keypoints[15]
        // Knee should not be significantly inside ankle (medial collapse)
        return leftKnee.x < leftAnkle.x - 0.03f && leftKnee.confidence > 0.3f
    }

    /** Torso leaning too far forward */
    private fun detectForwardLean(keypoints: List<Keypoint>, exercise: ExerciseType): Boolean {
        if (exercise != ExerciseType.SQUAT) return false
        val shoulder = keypoints[5]
        val ankle = keypoints[15]
        // Shoulder X should not be far ahead of ankle X
        return shoulder.x > ankle.x + 0.1f && shoulder.confidence > 0.3f
    }

    /** Shoulder position variance */
    private fun detectShoulderInstability(angles: Map<JointType, Float>, exercise: ExerciseType): Boolean {
        if (exercise != ExerciseType.SHOULDER_RAISE) return false
        val left = angles[JointType.LEFT_SHOULDER] ?: return false
        val right = angles[JointType.RIGHT_SHOULDER] ?: return false
        return abs(left - right) > 25f
    }

    /** Left/right angle difference > 15% */
    private fun detectAsymmetricLoading(angles: Map<JointType, Float>): Boolean {
        val leftKnee = angles[JointType.LEFT_KNEE] ?: return false
        val rightKnee = angles[JointType.RIGHT_KNEE] ?: return false
        val maxKnee = max(leftKnee, rightKnee).coerceAtLeast(1f)
        return abs(leftKnee - rightKnee) / maxKnee > 0.15f
    }

    /** Angle exceeding safe anatomical range */
    private fun detectJointOverload(angles: Map<JointType, Float>, exercise: ExerciseType): Boolean {
        val primary = angles[exercise.primaryJoint] ?: return false
        return primary < exercise.safeAngleMin || primary > exercise.safeAngleMax
    }
}

/**
 * Fatigue detection by tracking degradation in movement quality.
 */
class FatigueDetector {
    private val repQualities = mutableListOf<Float>()
    private val repDurations = mutableListOf<Long>()

    fun onRepCompleted(quality: Float, durationMs: Long) {
        repQualities.add(quality)
        repDurations.add(durationMs)
    }

    fun detectFatigue(): FatigueLevel {
        if (repQualities.size < 4) return FatigueLevel.NONE

        val initialQuality = repQualities.take(3).average()
        val recentQuality = repQualities.takeLast(3).average()
        val qualityDrop = if (initialQuality > 0) {
            ((initialQuality - recentQuality) / initialQuality * 100).toFloat()
        } else 0f

        val initialSpeed = repDurations.take(3).average()
        val recentSpeed = repDurations.takeLast(3).average()
        val speedIncrease = if (initialSpeed > 0) {
            ((recentSpeed - initialSpeed) / initialSpeed * 100).toFloat()
        } else 0f

        return when {
            qualityDrop > 30f || speedIncrease > 50f -> FatigueLevel.HIGH
            qualityDrop > 15f || speedIncrease > 25f -> FatigueLevel.MODERATE
            qualityDrop > 5f -> FatigueLevel.MILD
            else -> FatigueLevel.NONE
        }
    }

    fun reset() {
        repQualities.clear()
        repDurations.clear()
    }
}

/**
 * Range of Motion tracker for rehabilitation progress.
 */
class RangeOfMotionTracker {
    private val jointHistory = mutableMapOf<JointType, MutableList<Pair<Float, Long>>>()

    fun trackAngle(jointType: JointType, angle: Float, timestamp: Long = System.currentTimeMillis()) {
        jointHistory.getOrPut(jointType) { mutableListOf() }.add(angle to timestamp)
    }

    fun getCurrentRange(jointType: JointType): Pair<Float, Float>? {
        val history = jointHistory[jointType] ?: return null
        if (history.isEmpty()) return null
        val recent = history.takeLast(100)
        return recent.minOf { it.first } to recent.maxOf { it.first }
    }

    fun getProgress(jointType: JointType): Float {
        val range = getCurrentRange(jointType) ?: return 0f
        val targetROM = jointType.targetROM
        val achieved = range.second - range.first
        return (achieved / targetROM * 100f).coerceIn(0f, 100f)
    }

    fun reset() = jointHistory.clear()
}

/**
 * Generates real-time coaching feedback based on current exercise state.
 * Includes cooldown to prevent message spam.
 */
class FeedbackEngine {
    private var lastFeedbackTime = 0L
    private var lastFeedbackMessage = ""
    private val cooldownMs = 2500L

    fun generateFeedback(
        exercise: ExerciseType,
        angles: Map<JointType, Float>,
        repEvent: RepEvent?,
        risk: RiskAssessment,
        fatigue: FatigueLevel,
        symmetry: SymmetryReport
    ): FeedbackMessage? {
        val now = System.currentTimeMillis()
        if (now - lastFeedbackTime < cooldownMs) return null

        // Priority 1: Safety-critical risk feedback
        if (risk.overallRisk == RiskLevel.HIGH) {
            return emit(risk.activeFlags.firstOrNull() ?: "Watch your form!", FeedbackMessage.Severity.CRITICAL)
        }

        // Priority 2: Rep completion feedback
        if (repEvent != null) {
            return if (repEvent.isGoodRep) {
                emit("Great rep! ${repEvent.quality.toInt()}/100", FeedbackMessage.Severity.INFO)
            } else {
                emit(getFormCorrection(exercise, angles), FeedbackMessage.Severity.WARNING)
            }
        }

        // Priority 3: Fatigue warning
        if (fatigue == FatigueLevel.HIGH) {
            return emit("You look tired. Consider taking a break.", FeedbackMessage.Severity.WARNING)
        }

        // Priority 4: Symmetry hints
        if (symmetry.overallSymmetry < 80f) {
            val side = if (symmetry.weakSide == SymmetryReport.Side.LEFT) "left" else "right"
            return emit("Focus on your $side side for better balance", FeedbackMessage.Severity.INFO)
        }

        // Priority 5: Posture corrections
        if (risk.kneeValgus) return emit("Push your knees outward", FeedbackMessage.Severity.WARNING)
        if (risk.excessiveForwardLean) return emit("Straighten your back", FeedbackMessage.Severity.WARNING)

        return null
    }

    private fun getFormCorrection(exercise: ExerciseType, angles: Map<JointType, Float>): String {
        return when (exercise) {
            ExerciseType.SQUAT -> "Go deeper — keep knees aligned with toes"
            ExerciseType.BICEP_CURL -> "Full range of motion — extend fully"
            ExerciseType.SHOULDER_RAISE -> "Keep arms straight, raise higher"
            ExerciseType.LUNGE -> "Front knee should be over your ankle"
            ExerciseType.PUSHUP -> "Lower your chest closer to the ground"
            ExerciseType.KNEE_RAISE -> "Raise your knee higher toward your chest"
            ExerciseType.ARM_STRETCH -> "Extend your arms fully"
        }
    }

    private fun emit(msg: String, severity: FeedbackMessage.Severity): FeedbackMessage? {
        if (msg == lastFeedbackMessage) return null
        lastFeedbackTime = System.currentTimeMillis()
        lastFeedbackMessage = msg
        return FeedbackMessage(msg, severity)
    }

    fun reset() {
        lastFeedbackTime = 0L
        lastFeedbackMessage = ""
    }
}

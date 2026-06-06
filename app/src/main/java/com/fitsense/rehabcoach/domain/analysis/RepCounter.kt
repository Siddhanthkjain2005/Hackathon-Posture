package com.fitsense.rehabcoach.domain.analysis

import com.fitsense.rehabcoach.domain.models.*
import kotlin.math.max
import kotlin.math.min

/**
 * Rep counter using a two-state finite state machine.
 *
 * Ported from Rehabilitation-Posture-AI exercise_checker2.py state machine logic.
 * State transitions:
 *   IDLE/DOWN → UP (when angle crosses upThreshold)
 *   UP → DOWN (when angle crosses downThreshold) = 1 REP COMPLETED
 *
 * For exercises like bicep curl where "up" means a smaller angle,
 * the [isUpWhenAngleIncreases] flag on ExerciseType controls the comparison direction.
 */
class RepCounter {

    private var state: RepState = RepState.IDLE
    private var repCount: Int = 0
    private var currentRepMinAngle: Float = Float.MAX_VALUE
    private var currentRepMaxAngle: Float = Float.MIN_VALUE
    private var repStartTime: Long = 0L
    private val repDurations = mutableListOf<Long>()
    private val repQualities = mutableListOf<Float>()

    val currentRepCount: Int get() = repCount
    val currentState: RepState get() = state
    val averageRepTimeMs: Long
        get() = if (repDurations.isNotEmpty()) repDurations.average().toLong() else 0L

    /**
     * Update the state machine with a new angle measurement.
     * @return RepEvent if a rep was just completed, null otherwise
     */
    fun update(primaryAngle: Float, exercise: ExerciseType): RepEvent? {
        // Track angle range for current rep
        currentRepMinAngle = min(currentRepMinAngle, primaryAngle)
        currentRepMaxAngle = max(currentRepMaxAngle, primaryAngle)

        val meetsUp = if (exercise.isUpWhenAngleIncreases) {
            primaryAngle > exercise.upThreshold
        } else {
            primaryAngle < exercise.upThreshold
        }

        val meetsDown = if (exercise.isUpWhenAngleIncreases) {
            primaryAngle < exercise.downThreshold
        } else {
            primaryAngle > exercise.downThreshold
        }

        return when (state) {
            RepState.IDLE, RepState.DOWN -> {
                if (meetsDown) {
                    // Entering the "down" phase (e.g., squatting down, curling up)
                    state = RepState.DOWN
                    if (repStartTime == 0L) repStartTime = System.currentTimeMillis()
                }
                if (meetsUp && state == RepState.DOWN) {
                    // Transitioned through down and now back up — but for some exercises
                    // we need the inverse. Let's use a cleaner approach:
                    state = RepState.UP
                    repStartTime = System.currentTimeMillis()
                }
                null
            }
            RepState.UP -> {
                if (meetsDown) {
                    // Completed a rep! UP → DOWN transition
                    state = RepState.DOWN
                    repCount++

                    val duration = System.currentTimeMillis() - repStartTime
                    repDurations.add(duration)

                    // Assess rep quality based on ROM
                    val romAchieved = currentRepMaxAngle - currentRepMinAngle
                    val romTarget = exercise.romMaxTarget - exercise.romMinTarget
                    val quality = min(100f, (romAchieved / romTarget) * 100f).coerceIn(0f, 100f)

                    val isGoodRep = assessRomQuality(exercise)
                    repQualities.add(quality)

                    val event = RepEvent(
                        repNumber = repCount,
                        isGoodRep = isGoodRep,
                        quality = quality,
                        durationMs = duration,
                        minAngle = currentRepMinAngle,
                        maxAngle = currentRepMaxAngle,
                        feedback = if (isGoodRep) "Good Rep!" else "Improve your range of motion"
                    )

                    // Reset tracking for next rep
                    currentRepMinAngle = Float.MAX_VALUE
                    currentRepMaxAngle = Float.MIN_VALUE
                    repStartTime = System.currentTimeMillis()

                    event
                } else {
                    null
                }
            }
        }
    }

    /**
     * Assess ROM quality for the current rep.
     * Ported from exercise_checker.py ROM check logic.
     */
    private fun assessRomQuality(exercise: ExerciseType): Boolean {
        return if (exercise.isUpWhenAngleIncreases) {
            // e.g., Squat: min should be < romMinTarget AND max > romMaxTarget
            currentRepMinAngle < exercise.romMinTarget &&
            currentRepMaxAngle > exercise.romMaxTarget
        } else {
            // e.g., Bicep Curl: min should be < romMinTarget (fully curled)
            // AND max should be > romMaxTarget (fully extended)
            currentRepMinAngle < exercise.romMinTarget &&
            currentRepMaxAngle > exercise.romMaxTarget
        }
    }

    /** Reset the counter for a new session */
    fun reset() {
        state = RepState.IDLE
        repCount = 0
        currentRepMinAngle = Float.MAX_VALUE
        currentRepMaxAngle = Float.MIN_VALUE
        repStartTime = 0L
        repDurations.clear()
        repQualities.clear()
    }
}

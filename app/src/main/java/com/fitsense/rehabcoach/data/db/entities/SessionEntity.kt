package com.fitsense.rehabcoach.data.db.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Room entity representing a complete exercise session with multi-axis scoring.
 *
 * A session captures the full lifecycle of a patient performing an exercise, from
 * [startTime] to [endTime], along with comprehensive quality metrics computed by
 * the on-device inference pipeline. The scoring system uses six independent axes:
 *
 * | Score Axis     | What It Measures                                       |
 * |---------------|-------------------------------------------------------|
 * | postureScore  | Overall body alignment during the exercise              |
 * | movementScore | Smoothness and control of the movement pattern          |
 * | stabilityScore| Body steadiness and lack of compensatory sway           |
 * | romScore      | Range of motion relative to target angles               |
 * | consistencyScore | Rep-to-rep uniformity in timing and angles          |
 * | symmetryScore | Left-right balance (bilateral exercises only)           |
 *
 * All scores are normalized to 0.0–100.0. The [finalScore] is a weighted composite.
 *
 * @property id Unique session identifier (UUID-based or auto-generated).
 * @property userId Foreign key to the user who performed the session.
 * @property exerciseId Foreign key to the exercise performed.
 * @property startTime Epoch timestamp (ms) when the session started.
 * @property endTime Epoch timestamp (ms) when the session ended; 0 if in-progress.
 * @property totalReps Total number of repetitions detected.
 * @property goodReps Number of repetitions meeting quality thresholds.
 * @property postureScore Posture quality score (0–100).
 * @property movementScore Movement quality score (0–100).
 * @property stabilityScore Stability quality score (0–100).
 * @property romScore Range-of-motion quality score (0–100).
 * @property consistencyScore Rep consistency quality score (0–100).
 * @property symmetryScore Bilateral symmetry quality score (0–100).
 * @property finalScore Weighted composite of all axis scores (0–100).
 * @property riskLevel Injury risk assessment: "low", "medium", or "high".
 * @property fatigueLevel Detected fatigue level: "none", "mild", "moderate", or "severe".
 * @property avgRepTimeMs Average time per repetition in milliseconds.
 * @property runtime SNPE runtime used: "CPU", "GPU", or "NPU".
 * @property avgLatencyMs Average inference latency per frame in milliseconds.
 * @property avgFps Average frames-per-second achieved during the session.
 */
@Entity(
    tableName = "sessions",
    foreignKeys = [
        ForeignKey(
            entity = UserEntity::class,
            parentColumns = ["id"],
            childColumns = ["user_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = ExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["exercise_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["user_id"]),
        Index(value = ["exercise_id"]),
        Index(value = ["user_id", "exercise_id"])
    ]
)
data class SessionEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0,

    @ColumnInfo(name = "user_id")
    val userId: Int,

    @ColumnInfo(name = "exercise_id")
    val exerciseId: Int,

    @ColumnInfo(name = "start_time")
    val startTime: Long,

    @ColumnInfo(name = "end_time")
    val endTime: Long = 0L,

    @ColumnInfo(name = "total_reps")
    val totalReps: Int = 0,

    @ColumnInfo(name = "good_reps")
    val goodReps: Int = 0,

    @ColumnInfo(name = "posture_score")
    val postureScore: Float = 0f,

    @ColumnInfo(name = "movement_score")
    val movementScore: Float = 0f,

    @ColumnInfo(name = "stability_score")
    val stabilityScore: Float = 0f,

    @ColumnInfo(name = "rom_score")
    val romScore: Float = 0f,

    @ColumnInfo(name = "consistency_score")
    val consistencyScore: Float = 0f,

    @ColumnInfo(name = "symmetry_score")
    val symmetryScore: Float = 0f,

    @ColumnInfo(name = "final_score")
    val finalScore: Float = 0f,

    @ColumnInfo(name = "risk_level")
    val riskLevel: String = RISK_LOW,

    @ColumnInfo(name = "fatigue_level")
    val fatigueLevel: String = FATIGUE_NONE,

    @ColumnInfo(name = "avg_rep_time_ms")
    val avgRepTimeMs: Long = 0L,

    @ColumnInfo(name = "runtime")
    val runtime: String = "NPU",

    @ColumnInfo(name = "avg_latency_ms")
    val avgLatencyMs: Float = 0f,

    @ColumnInfo(name = "avg_fps")
    val avgFps: Float = 0f
) {
    /** Duration of the session in milliseconds, or 0 if session is still active. */
    val durationMs: Long
        get() = if (endTime > 0) endTime - startTime else 0L

    /** Ratio of good reps to total reps, or 0 if no reps recorded. */
    val goodRepRatio: Float
        get() = if (totalReps > 0) goodReps.toFloat() / totalReps else 0f

    /** Whether this session is still in progress (endTime not set). */
    val isActive: Boolean
        get() = endTime == 0L

    companion object {
        const val RISK_LOW = "low"
        const val RISK_MEDIUM = "medium"
        const val RISK_HIGH = "high"

        const val FATIGUE_NONE = "none"
        const val FATIGUE_MILD = "mild"
        const val FATIGUE_MODERATE = "moderate"
        const val FATIGUE_SEVERE = "severe"
    }
}

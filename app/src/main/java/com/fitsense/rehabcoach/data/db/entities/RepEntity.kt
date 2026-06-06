package com.fitsense.rehabcoach.data.db.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Room entity representing a single repetition within an exercise session.
 *
 * Each rep records the biomechanical data captured by the on-device pose estimation
 * pipeline during one complete movement cycle. The [minAngle] and [maxAngle] fields
 * represent the primary joint angle range (in degrees), while [leftAngle] and [rightAngle]
 * capture bilateral data for exercises that track both sides independently (e.g., squats).
 *
 * A rep is classified as "good" ([isGoodRep] = true) when:
 * - The range of motion meets the exercise-specific threshold
 * - The posture score exceeds the minimum quality gate
 * - The movement was controlled (no excessive speed)
 *
 * @property id Auto-generated primary key.
 * @property sessionId Foreign key to the parent [SessionEntity].
 * @property repNumber Sequential 1-based rep number within the session.
 * @property isGoodRep Whether this rep met all quality thresholds.
 * @property minAngle Minimum primary joint angle during the rep (degrees).
 * @property maxAngle Maximum primary joint angle during the rep (degrees).
 * @property durationMs Duration of this repetition in milliseconds.
 * @property postureScore Posture quality score for this specific rep (0–100).
 * @property romScore Range-of-motion score for this specific rep (0–100).
 * @property leftAngle Peak angle on the left side (bilateral exercises only, nullable).
 * @property rightAngle Peak angle on the right side (bilateral exercises only, nullable).
 * @property timestamp Epoch timestamp (ms) when this rep was completed.
 */
@Entity(
    tableName = "rep_records",
    foreignKeys = [
        ForeignKey(
            entity = SessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["session_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["session_id"])
    ]
)
data class RepEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0,

    @ColumnInfo(name = "session_id")
    val sessionId: Long,

    @ColumnInfo(name = "rep_number")
    val repNumber: Int,

    @ColumnInfo(name = "is_good_rep")
    val isGoodRep: Boolean,

    @ColumnInfo(name = "min_angle")
    val minAngle: Float,

    @ColumnInfo(name = "max_angle")
    val maxAngle: Float,

    @ColumnInfo(name = "duration_ms")
    val durationMs: Long,

    @ColumnInfo(name = "posture_score")
    val postureScore: Float,

    @ColumnInfo(name = "rom_score")
    val romScore: Float,

    @ColumnInfo(name = "left_angle")
    val leftAngle: Float? = null,

    @ColumnInfo(name = "right_angle")
    val rightAngle: Float? = null,

    @ColumnInfo(name = "timestamp")
    val timestamp: Long = System.currentTimeMillis()
) {
    /** The total range of motion achieved in this rep (max - min angle). */
    val rangeOfMotion: Float
        get() = maxAngle - minAngle

    /**
     * Computes the bilateral symmetry ratio (0.0–1.0).
     *
     * Returns 1.0 (perfect symmetry) if both angles are equal, and lower
     * values as the asymmetry increases. Returns null if either side's
     * angle data is unavailable.
     */
    val symmetryRatio: Float?
        get() {
            val left = leftAngle ?: return null
            val right = rightAngle ?: return null
            val maxVal = maxOf(left, right)
            return if (maxVal > 0f) minOf(left, right) / maxVal else 1f
        }
}

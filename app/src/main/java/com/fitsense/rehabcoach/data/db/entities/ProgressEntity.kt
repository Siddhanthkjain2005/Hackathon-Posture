package com.fitsense.rehabcoach.data.db.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Room entity representing day-level aggregated progress for a user-exercise pair.
 *
 * Progress records are computed at the end of each day (or session) and provide
 * longitudinal tracking of rehabilitation metrics. Each record aggregates all
 * sessions for a specific user-exercise combination on a given date.
 *
 * The trend fields ([romProgress], [symmetryProgress], [riskTrend]) capture
 * delta values relative to the previous period:
 * - Positive values indicate improvement
 * - Negative values indicate regression
 * - Zero indicates no change
 *
 * @property id Auto-generated primary key.
 * @property userId Foreign key to the user.
 * @property exerciseId Foreign key to the exercise.
 * @property date Day-level epoch timestamp (ms), normalized to midnight UTC.
 * @property avgScore Average final score across all sessions on this date (0–100).
 * @property totalReps Total number of repetitions performed on this date.
 * @property romProgress Delta change in range-of-motion score vs. previous period.
 * @property symmetryProgress Delta change in symmetry score vs. previous period.
 * @property riskTrend Delta change in risk level assessment vs. previous period.
 */
@Entity(
    tableName = "progress_records",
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
        Index(value = ["user_id", "exercise_id", "date"], unique = true)
    ]
)
data class ProgressEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0,

    @ColumnInfo(name = "user_id")
    val userId: Int,

    @ColumnInfo(name = "exercise_id")
    val exerciseId: Int,

    @ColumnInfo(name = "date")
    val date: Long,

    @ColumnInfo(name = "avg_score")
    val avgScore: Float,

    @ColumnInfo(name = "total_reps")
    val totalReps: Int,

    @ColumnInfo(name = "rom_progress")
    val romProgress: Float = 0f,

    @ColumnInfo(name = "symmetry_progress")
    val symmetryProgress: Float = 0f,

    @ColumnInfo(name = "risk_trend")
    val riskTrend: Float = 0f
) {
    companion object {
        /**
         * Normalizes an epoch timestamp to midnight UTC of the same day.
         *
         * This ensures consistent day-level bucketing regardless of the
         * time-of-day when sessions were performed.
         *
         * @param epochMs Epoch timestamp in milliseconds.
         * @return Epoch timestamp rounded down to midnight UTC.
         */
        fun normalizeDateToMidnight(epochMs: Long): Long {
            val dayMs = 24L * 60L * 60L * 1000L
            return (epochMs / dayMs) * dayMs
        }
    }
}

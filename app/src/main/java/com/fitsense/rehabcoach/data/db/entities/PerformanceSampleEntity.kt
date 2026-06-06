package com.fitsense.rehabcoach.data.db.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "performance_samples",
    indices = [
        Index(value = ["runtime"]),
        Index(value = ["user_id", "exercise_id"]),
        Index(value = ["session_id"]),
        Index(value = ["timestamp"])
    ]
)
data class PerformanceSampleEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0,

    @ColumnInfo(name = "user_id")
    val userId: Int,

    @ColumnInfo(name = "exercise_id")
    val exerciseId: Int,

    @ColumnInfo(name = "session_id")
    val sessionId: Long? = null,

    @ColumnInfo(name = "runtime")
    val runtime: String,

    @ColumnInfo(name = "source")
    val source: String,

    @ColumnInfo(name = "timestamp")
    val timestamp: Long,

    @ColumnInfo(name = "detector_latency_ms")
    val detectorLatencyMs: Float,

    @ColumnInfo(name = "pose_latency_ms")
    val poseLatencyMs: Float,

    @ColumnInfo(name = "total_latency_ms")
    val totalLatencyMs: Float,

    @ColumnInfo(name = "fps")
    val fps: Float,

    @ColumnInfo(name = "is_native")
    val isNative: Boolean
)

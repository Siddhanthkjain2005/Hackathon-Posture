package com.fitsense.rehabcoach.data.db.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Room entity representing a many-to-many relationship between users and exercises.
 *
 * This junction table tracks which exercises are assigned to which patients.
 * Doctors assign exercises to patients through this table. Foreign keys enforce
 * referential integrity with cascade deletion — if a user or exercise is deleted,
 * corresponding assignment records are automatically removed.
 *
 * A composite index on ([userId], [exerciseId]) prevents duplicate assignments
 * and optimizes lookup queries.
 *
 * @property id Auto-generated primary key.
 * @property userId Foreign key referencing [UserEntity.id].
 * @property exerciseId Foreign key referencing [ExerciseEntity.id].
 */
@Entity(
    tableName = "user_exercises",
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
        Index(value = ["user_id", "exercise_id"], unique = true)
    ]
)
data class UserExerciseEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Int = 0,

    @ColumnInfo(name = "user_id")
    val userId: Int,

    @ColumnInfo(name = "exercise_id")
    val exerciseId: Int
)

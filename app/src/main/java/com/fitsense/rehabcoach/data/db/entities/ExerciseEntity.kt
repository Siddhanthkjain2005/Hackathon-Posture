package com.fitsense.rehabcoach.data.db.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Enumeration of supported exercise types in the FitSense Rehab Coach system.
 *
 * Each type corresponds to a specific physical therapy movement with its own
 * pose-estimation keypoint analysis pipeline in the native C++ inference engine.
 */
enum class ExerciseType {
    /** Standard bicep curl movement tracking elbow flexion/extension. */
    BICEP_CURL,
    /** Shoulder press movement tracking arm elevation and symmetry. */
    SHOULDER_PRESS,
    /** Squat movement tracking hip and knee flexion angles. */
    SQUAT,
    /** Lateral arm raise tracking shoulder abduction range. */
    LATERAL_RAISE,
    /** Knee extension for post-operative knee rehabilitation. */
    KNEE_EXTENSION,
    /** Standing hip abduction for hip rehabilitation. */
    HIP_ABDUCTION,
    /** Elbow flexion/extension for elbow injury rehabilitation. */
    ELBOW_FLEXION
}

/**
 * Room entity representing a rehabilitation exercise in the system.
 *
 * Each exercise has a unique [title], a classification [type] from [ExerciseType],
 * and configurable targets for repetitions and sets. The [difficulty] field uses
 * a 1–5 scale where 1 = easiest and 5 = hardest.
 *
 * @property id Auto-generated primary key.
 * @property title Unique human-readable exercise name.
 * @property type String representation of [ExerciseType] enum name.
 * @property description Detailed instruction text for performing the exercise.
 * @property targetReps Default target number of repetitions per set.
 * @property targetSets Default target number of sets per session.
 * @property difficulty Difficulty rating from 1 (easiest) to 5 (hardest).
 */
@Entity(
    tableName = "exercises",
    indices = [Index(value = ["title"], unique = true)]
)
data class ExerciseEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Int = 0,

    @ColumnInfo(name = "title")
    val title: String,

    @ColumnInfo(name = "type")
    val type: String,

    @ColumnInfo(name = "description")
    val description: String,

    @ColumnInfo(name = "target_reps")
    val targetReps: Int,

    @ColumnInfo(name = "target_sets")
    val targetSets: Int,

    @ColumnInfo(name = "difficulty")
    val difficulty: Int
) {
    /**
     * Returns the [ExerciseType] enum value corresponding to [type].
     *
     * @return The matching [ExerciseType], or null if the type string is invalid.
     */
    fun exerciseType(): ExerciseType? = try {
        ExerciseType.valueOf(type)
    } catch (_: IllegalArgumentException) {
        null
    }

    companion object {
        /**
         * Creates a list of all default exercises to pre-populate the database.
         *
         * Each exercise includes clinically appropriate defaults for target reps,
         * sets, difficulty, and a descriptive instruction string.
         */
        fun createDefaults(): List<ExerciseEntity> = listOf(
            ExerciseEntity(
                title = "Bicep Curl",
                type = ExerciseType.BICEP_CURL.name,
                description = "Stand with feet shoulder-width apart, hold weights at your sides with palms facing forward. " +
                        "Curl the weights toward your shoulders by bending at the elbow, keeping upper arms stationary. " +
                        "Slowly lower back to starting position. Maintain a straight back throughout.",
                targetReps = 12,
                targetSets = 3,
                difficulty = 2
            ),
            ExerciseEntity(
                title = "Shoulder Press",
                type = ExerciseType.SHOULDER_PRESS.name,
                description = "Stand or sit with feet flat on the floor. Hold weights at shoulder height with palms facing forward. " +
                        "Press the weights overhead until arms are fully extended. Slowly lower back to shoulder height. " +
                        "Keep core engaged and avoid arching your back.",
                targetReps = 10,
                targetSets = 3,
                difficulty = 3
            ),
            ExerciseEntity(
                title = "Squat",
                type = ExerciseType.SQUAT.name,
                description = "Stand with feet shoulder-width apart, toes slightly turned out. Lower your body by bending knees " +
                        "and pushing hips back as if sitting in a chair. Keep chest up and knees tracking over toes. " +
                        "Lower until thighs are parallel to the floor, then drive through heels to stand.",
                targetReps = 15,
                targetSets = 3,
                difficulty = 3
            ),
            ExerciseEntity(
                title = "Lateral Raise",
                type = ExerciseType.LATERAL_RAISE.name,
                description = "Stand with feet hip-width apart, arms at your sides holding light weights. " +
                        "Raise both arms out to the sides until they reach shoulder height, keeping a slight bend in the elbows. " +
                        "Hold briefly at the top, then slowly lower back down. Avoid shrugging shoulders.",
                targetReps = 12,
                targetSets = 3,
                difficulty = 2
            ),
            ExerciseEntity(
                title = "Knee Extension",
                type = ExerciseType.KNEE_EXTENSION.name,
                description = "Sit in a chair with feet flat on the floor. Slowly extend one leg out in front of you " +
                        "until the knee is straight. Hold for 2 seconds, then slowly lower back down. " +
                        "Keep your back pressed against the chair throughout the movement.",
                targetReps = 10,
                targetSets = 3,
                difficulty = 1
            ),
            ExerciseEntity(
                title = "Hip Abduction",
                type = ExerciseType.HIP_ABDUCTION.name,
                description = "Stand upright holding onto a chair or wall for balance. Slowly lift one leg out to the side, " +
                        "keeping the leg straight and toes pointing forward. Raise until you feel tension in the outer hip. " +
                        "Hold for 1 second, then slowly lower. Keep torso upright throughout.",
                targetReps = 10,
                targetSets = 3,
                difficulty = 2
            ),
            ExerciseEntity(
                title = "Elbow Flexion",
                type = ExerciseType.ELBOW_FLEXION.name,
                description = "Sit or stand with your arm at your side, palm facing forward. Slowly bend the elbow, " +
                        "bringing your hand toward your shoulder. Hold at the top for 2 seconds, then slowly straighten. " +
                        "Use light resistance or no weight initially. Focus on controlled, smooth motion.",
                targetReps = 12,
                targetSets = 3,
                difficulty = 1
            )
        )
    }
}

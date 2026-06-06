package com.fitsense.rehabcoach.domain.models

/**
 * Exercise types supported by FitSense Rehab Coach.
 * Each exercise has angle thresholds for state machine transitions,
 * ROM targets, and safe angle ranges.
 *
 * Thresholds ported from Rehabilitation-Posture-AI exercise_checker2.py
 */
enum class ExerciseType(
    val displayName: String,
    val upThreshold: Float,
    val downThreshold: Float,
    val romMinTarget: Float,
    val romMaxTarget: Float,
    val safeAngleMin: Float,
    val safeAngleMax: Float,
    val primaryJoint: JointType,
    val isUpWhenAngleIncreases: Boolean,
    val description: String,
    val instructions: List<String>,
    val difficulty: String = "MEDIUM"
) {
    SQUAT(
        displayName = "Squat",
        upThreshold = 160f,   // Standing: knee angle > 160°
        downThreshold = 90f,  // Squatting: knee angle < 90°
        romMinTarget = 80f,
        romMaxTarget = 160f,
        safeAngleMin = 50f,
        safeAngleMax = 180f,
        primaryJoint = JointType.LEFT_KNEE,
        isUpWhenAngleIncreases = true,
        description = "Stand with feet shoulder-width apart, lower your body by bending your knees",
        instructions = listOf(
            "Stand with feet shoulder-width apart",
            "Keep your back straight and core engaged",
            "Lower your body until thighs are parallel to the ground",
            "Push through your heels to return to standing"
        ),
        difficulty = "MEDIUM"
    ),
    LUNGE(
        displayName = "Lunge",
        upThreshold = 160f,
        downThreshold = 90f,
        romMinTarget = 85f,
        romMaxTarget = 165f,
        safeAngleMin = 60f,
        safeAngleMax = 180f,
        primaryJoint = JointType.LEFT_KNEE,
        isUpWhenAngleIncreases = true,
        description = "Step forward and lower your back knee toward the ground",
        instructions = listOf(
            "Stand upright with feet together",
            "Step one foot forward about 2 feet",
            "Lower your back knee toward the ground",
            "Keep front knee over ankle, push back up"
        ),
        difficulty = "MEDIUM"
    ),
    PUSHUP(
        displayName = "Push-Up",
        upThreshold = 160f,
        downThreshold = 90f,
        romMinTarget = 70f,
        romMaxTarget = 170f,
        safeAngleMin = 50f,
        safeAngleMax = 180f,
        primaryJoint = JointType.LEFT_ELBOW,
        isUpWhenAngleIncreases = true,
        description = "Lower your body to the ground and push back up",
        instructions = listOf(
            "Start in a plank position with arms straight",
            "Lower your chest toward the ground",
            "Keep your body in a straight line",
            "Push back up to the starting position"
        ),
        difficulty = "HARD"
    ),
    SHOULDER_RAISE(
        displayName = "Shoulder Raise",
        upThreshold = 75f,   // Raised: shoulder angle > 75°
        downThreshold = 30f, // Lowered: shoulder angle < 30°
        romMinTarget = 20f,
        romMaxTarget = 80f,
        safeAngleMin = 0f,
        safeAngleMax = 180f,
        primaryJoint = JointType.LEFT_SHOULDER_ABDUCTION,
        isUpWhenAngleIncreases = true,
        description = "Raise your arms laterally to shoulder height",
        instructions = listOf(
            "Stand with arms at your sides",
            "Slowly raise arms to shoulder height",
            "Keep arms straight throughout the movement",
            "Lower arms back to starting position"
        ),
        difficulty = "EASY"
    ),
    ARM_STRETCH(
        displayName = "Arm Stretch",
        upThreshold = 160f,
        downThreshold = 90f,
        romMinTarget = 90f,
        romMaxTarget = 170f,
        safeAngleMin = 30f,
        safeAngleMax = 180f,
        primaryJoint = JointType.LEFT_ELBOW,
        isUpWhenAngleIncreases = true,
        description = "Extend and flex your arms for mobility",
        instructions = listOf(
            "Start with arms bent at 90 degrees",
            "Extend arms fully forward",
            "Hold for a moment at full extension",
            "Return to starting position"
        ),
        difficulty = "EASY"
    ),
    KNEE_RAISE(
        displayName = "Knee Raise",
        upThreshold = 120f,
        downThreshold = 70f,
        romMinTarget = 60f,
        romMaxTarget = 150f,
        safeAngleMin = 40f,
        safeAngleMax = 180f,
        primaryJoint = JointType.LEFT_HIP,
        isUpWhenAngleIncreases = false,
        description = "Raise your knee toward your chest",
        instructions = listOf(
            "Stand upright with feet together",
            "Raise one knee toward your chest",
            "Keep your back straight",
            "Lower the leg and repeat"
        ),
        difficulty = "EASY"
    ),
    BICEP_CURL(
        displayName = "Bicep Curl",
        upThreshold = 70f,   // Curled: elbow angle < 70°
        downThreshold = 150f, // Extended: elbow angle > 150°
        romMinTarget = 60f,
        romMaxTarget = 160f,
        safeAngleMin = 20f,
        safeAngleMax = 180f,
        primaryJoint = JointType.LEFT_ELBOW,
        isUpWhenAngleIncreases = false,
        description = "Curl your forearms toward your shoulders",
        instructions = listOf(
            "Stand with arms extended at your sides",
            "Curl your forearms toward your shoulders",
            "Keep your elbows close to your body",
            "Lower slowly back to starting position"
        ),
        difficulty = "EASY"
    );

    companion object {
        fun fromString(name: String): ExerciseType? {
            return entries.firstOrNull {
                it.name.equals(name, ignoreCase = true) ||
                it.displayName.equals(name, ignoreCase = true)
            }
        }
    }
}

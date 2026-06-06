package com.fitsense.rehabcoach.domain.models

/**
 * Enumeration of all trackable joint types in the human body.
 *
 * Each joint type corresponds to a specific anatomical joint that can be
 * measured using the COCO 17-keypoint pose estimation model. The [targetROM]
 * property defines the ideal range of motion (in degrees) for rehabilitation
 * purposes.
 *
 * Joint angles are calculated using three keypoints:
 * - The proximal keypoint (closer to body center)
 * - The joint keypoint (the vertex of the angle)
 * - The distal keypoint (farther from body center)
 *
 * @property targetROM The target range of motion in degrees for full rehabilitation.
 *                     This represents the ideal angular range a patient should achieve.
 */
enum class JointType(val targetROM: Float) {

    /** Left elbow joint — formed by left shoulder, left elbow, left wrist (COCO: 5, 7, 9) */
    LEFT_ELBOW(targetROM = 145f),

    /** Right elbow joint — formed by right shoulder, right elbow, right wrist (COCO: 6, 8, 10) */
    RIGHT_ELBOW(targetROM = 145f),

    /** Left shoulder flexion — formed by left hip, left shoulder, left elbow (COCO: 11, 5, 7) */
    LEFT_SHOULDER(targetROM = 180f),

    /** Right shoulder flexion — formed by right hip, right shoulder, right elbow (COCO: 12, 6, 8) */
    RIGHT_SHOULDER(targetROM = 180f),

    /** Left knee joint — formed by left hip, left knee, left ankle (COCO: 11, 13, 15) */
    LEFT_KNEE(targetROM = 135f),

    /** Right knee joint — formed by right hip, right knee, right ankle (COCO: 12, 14, 16) */
    RIGHT_KNEE(targetROM = 135f),

    /** Left hip flexion — formed by left shoulder, left hip, left knee (COCO: 5, 11, 13) */
    LEFT_HIP(targetROM = 120f),

    /** Right hip flexion — formed by right shoulder, right hip, right knee (COCO: 6, 12, 14) */
    RIGHT_HIP(targetROM = 120f),

    /** Left shoulder abduction — formed by left hip, left shoulder, left elbow (COCO: 11, 5, 7) */
    LEFT_SHOULDER_ABDUCTION(targetROM = 180f),

    /** Right shoulder abduction — formed by right hip, right shoulder, right elbow (COCO: 12, 6, 8) */
    RIGHT_SHOULDER_ABDUCTION(targetROM = 180f),

    /** Left neck lateral — formed by left shoulder, midpoint of ears, nose (COCO: 5, midpoint, 0) */
    NECK_LEFT(targetROM = 45f),

    /** Right neck lateral — formed by right shoulder, midpoint of ears, nose (COCO: 6, midpoint, 0) */
    NECK_RIGHT(targetROM = 45f),

    /** Left torso — formed by left shoulder, left hip, left knee (COCO: 5, 11, 13) */
    LEFT_TORSO(targetROM = 90f),

    /** Right torso — formed by right shoulder, right hip, right knee (COCO: 6, 12, 14) */
    RIGHT_TORSO(targetROM = 90f);

    companion object {
        /**
         * Returns the contralateral (opposite-side) joint for bilateral comparison.
         *
         * @param joint The joint type to find the opposite of.
         * @return The contralateral joint type, or null if no pair exists.
         */
        fun getContralateral(joint: JointType): JointType? = when (joint) {
            LEFT_ELBOW -> RIGHT_ELBOW
            RIGHT_ELBOW -> LEFT_ELBOW
            LEFT_SHOULDER -> RIGHT_SHOULDER
            RIGHT_SHOULDER -> LEFT_SHOULDER
            LEFT_KNEE -> RIGHT_KNEE
            RIGHT_KNEE -> LEFT_KNEE
            LEFT_HIP -> RIGHT_HIP
            RIGHT_HIP -> LEFT_HIP
            LEFT_SHOULDER_ABDUCTION -> RIGHT_SHOULDER_ABDUCTION
            RIGHT_SHOULDER_ABDUCTION -> LEFT_SHOULDER_ABDUCTION
            NECK_LEFT -> NECK_RIGHT
            NECK_RIGHT -> NECK_LEFT
            LEFT_TORSO -> RIGHT_TORSO
            RIGHT_TORSO -> LEFT_TORSO
        }

        /**
         * Returns all left-side joint types for bilateral analysis.
         */
        val leftSideJoints: List<JointType> = listOf(
            LEFT_ELBOW, LEFT_SHOULDER, LEFT_KNEE, LEFT_HIP,
            LEFT_SHOULDER_ABDUCTION, NECK_LEFT, LEFT_TORSO
        )

        /**
         * Returns all right-side joint types for bilateral analysis.
         */
        val rightSideJoints: List<JointType> = listOf(
            RIGHT_ELBOW, RIGHT_SHOULDER, RIGHT_KNEE, RIGHT_HIP,
            RIGHT_SHOULDER_ABDUCTION, NECK_RIGHT, RIGHT_TORSO
        )

        /**
         * Returns all arm-related joint types.
         */
        val armJoints: List<JointType> = listOf(
            LEFT_ELBOW, RIGHT_ELBOW, LEFT_SHOULDER, RIGHT_SHOULDER,
            LEFT_SHOULDER_ABDUCTION, RIGHT_SHOULDER_ABDUCTION
        )

        /**
         * Returns all leg-related joint types.
         */
        val legJoints: List<JointType> = listOf(
            LEFT_KNEE, RIGHT_KNEE, LEFT_HIP, RIGHT_HIP
        )
    }
}

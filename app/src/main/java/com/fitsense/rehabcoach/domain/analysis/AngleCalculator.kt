package com.fitsense.rehabcoach.domain.analysis

import com.fitsense.rehabcoach.domain.models.JointType
import com.fitsense.rehabcoach.domain.models.Keypoint
import kotlin.math.*

/**
 * 3D joint angle calculator.
 *
 * Ported from Rehabilitation-Posture-AI model/exercise_checker.py
 * Uses dot product formula: angle = arccos(dot(ba,bc) / (|ba|×|bc|))
 */
object AngleCalculator {

    /**
     * Calculate the angle at vertex point [b] formed by points a-b-c.
     * Returns angle in degrees [0, 180].
     *
     * Ported from: exercise_checker.py calculate_angle() (line 14-28)
     */
    fun calculateAngle(a: Keypoint, b: Keypoint, c: Keypoint): Float {
        // Vector from b to a
        val baX = a.x - b.x
        val baY = a.y - b.y

        // Vector from b to c
        val bcX = c.x - b.x
        val bcY = c.y - b.y

        val dotProduct = baX * bcX + baY * bcY
        val magnitudeBA = sqrt(baX * baX + baY * baY)
        val magnitudeBC = sqrt(bcX * bcX + bcY * bcY)

        if (magnitudeBA < 1e-6f || magnitudeBC < 1e-6f) return 0f

        val cosineAngle = (dotProduct / (magnitudeBA * magnitudeBC)).coerceIn(-1f, 1f)
        return Math.toDegrees(acos(cosineAngle).toDouble()).toFloat()
    }

    /**
     * Calculate all meaningful joint angles from 17 COCO keypoints.
     * Returns a map of JointType → angle in degrees.
     *
     * COCO indices:
     * 0:Nose, 1:LEye, 2:REye, 3:LEar, 4:REar,
     * 5:LShoulder, 6:RShoulder, 7:LElbow, 8:RElbow,
     * 9:LWrist, 10:RWrist, 11:LHip, 12:RHip,
     * 13:LKnee, 14:RKnee, 15:LAnkle, 16:RAnkle
     */
    fun calculateAllAngles(keypoints: List<Keypoint>): Map<JointType, Float> {
        if (keypoints.size < 17) return emptyMap()

        val kp = keypoints
        val confThreshold = 0.3f
        val angles = mutableMapOf<JointType, Float>()

        fun safeAngle(a: Int, b: Int, c: Int, joint: JointType) {
            if (kp[a].confidence >= confThreshold &&
                kp[b].confidence >= confThreshold &&
                kp[c].confidence >= confThreshold) {
                angles[joint] = calculateAngle(kp[a], kp[b], kp[c])
            }
        }

        // Arms — elbow angles (shoulder-elbow-wrist)
        safeAngle(5, 7, 9, JointType.LEFT_ELBOW)
        safeAngle(6, 8, 10, JointType.RIGHT_ELBOW)

        // Shoulder angles (hip-shoulder-elbow)
        safeAngle(11, 5, 7, JointType.LEFT_SHOULDER)
        safeAngle(12, 6, 8, JointType.RIGHT_SHOULDER)

        // Shoulder abduction (same as shoulder for lateral raise)
        safeAngle(11, 5, 7, JointType.LEFT_SHOULDER_ABDUCTION)
        safeAngle(12, 6, 8, JointType.RIGHT_SHOULDER_ABDUCTION)

        // Legs — knee angles (hip-knee-ankle)
        safeAngle(11, 13, 15, JointType.LEFT_KNEE)
        safeAngle(12, 14, 16, JointType.RIGHT_KNEE)

        // Hip angles (shoulder-hip-knee)
        safeAngle(5, 11, 13, JointType.LEFT_HIP)
        safeAngle(6, 12, 14, JointType.RIGHT_HIP)

        // Torso (shoulder-hip-knee) — same as hip for posture check
        safeAngle(5, 11, 13, JointType.LEFT_TORSO)
        safeAngle(6, 12, 14, JointType.RIGHT_TORSO)

        return angles
    }

    /**
     * Get the primary angle for an exercise type.
     */
    fun getPrimaryAngle(
        angles: Map<JointType, Float>,
        primaryJoint: JointType
    ): Float? = angles[primaryJoint]
}

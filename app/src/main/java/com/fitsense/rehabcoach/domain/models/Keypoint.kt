package com.fitsense.rehabcoach.domain.models

import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sqrt

/**
 * Represents a single body keypoint detected by the COCO 17-keypoint pose estimation model.
 *
 * Each keypoint has a 2D position (x, y) in normalized coordinates [0.0, 1.0]
 * relative to the input image dimensions, a confidence score indicating detection
 * reliability, and an integer ID mapping to the COCO keypoint index.
 *
 * @property x Normalized x-coordinate (0.0 = left edge, 1.0 = right edge).
 * @property y Normalized y-coordinate (0.0 = top edge, 1.0 = bottom edge).
 * @property confidence Detection confidence score in range [0.0, 1.0].
 *                       Higher values indicate more reliable detections.
 * @property id COCO keypoint index (0–16). See [CocoKeypoints] for constants.
 */
data class Keypoint(
    val x: Float,
    val y: Float,
    val confidence: Float,
    val id: Int
) {
    /**
     * Returns true if this keypoint has sufficient confidence for use in
     * angle calculations and analysis. The threshold is set conservatively
     * to avoid noisy or spurious detections.
     */
    fun isConfident(threshold: Float = DEFAULT_CONFIDENCE_THRESHOLD): Boolean =
        confidence >= threshold

    /**
     * Calculates the Euclidean distance to another keypoint.
     *
     * @param other The target keypoint.
     * @return The Euclidean distance in normalized coordinate space.
     */
    fun distanceTo(other: Keypoint): Float =
        hypot((x - other.x).toDouble(), (y - other.y).toDouble()).toFloat()

    /**
     * Returns the midpoint between this keypoint and another.
     *
     * @param other The other keypoint.
     * @return A new [Keypoint] at the midpoint with averaged confidence and id = -1.
     */
    fun midpoint(other: Keypoint): Keypoint = Keypoint(
        x = (x + other.x) / 2f,
        y = (y + other.y) / 2f,
        confidence = (confidence + other.confidence) / 2f,
        id = -1
    )

    /**
     * Calculates the angle (in radians) from this keypoint to another,
     * measured counter-clockwise from the positive x-axis.
     *
     * @param other The target keypoint.
     * @return The angle in radians in range [-π, π].
     */
    fun angleTo(other: Keypoint): Float =
        atan2((other.y - y).toDouble(), (other.x - x).toDouble()).toFloat()

    /**
     * Returns a scaled copy of this keypoint to actual pixel coordinates.
     *
     * @param imageWidth The width of the image in pixels.
     * @param imageHeight The height of the image in pixels.
     * @return A new [Keypoint] with pixel coordinates.
     */
    fun toPixelCoordinates(imageWidth: Int, imageHeight: Int): Keypoint = Keypoint(
        x = x * imageWidth,
        y = y * imageHeight,
        confidence = confidence,
        id = id
    )

    companion object {
        /** Default confidence threshold for considering a keypoint as reliably detected. */
        const val DEFAULT_CONFIDENCE_THRESHOLD: Float = 0.3f

        /** Higher confidence threshold for critical calculations requiring accuracy. */
        const val HIGH_CONFIDENCE_THRESHOLD: Float = 0.5f

        /**
         * Creates an invalid/empty keypoint used as a placeholder when detection fails.
         */
        fun invalid(id: Int = -1): Keypoint = Keypoint(
            x = 0f,
            y = 0f,
            confidence = 0f,
            id = id
        )

        /**
         * Calculates the centroid of a list of keypoints, ignoring those
         * below the confidence threshold.
         *
         * @param keypoints The list of keypoints.
         * @param confidenceThreshold Minimum confidence to include in calculation.
         * @return The centroid keypoint, or [invalid] if no keypoints qualify.
         */
        fun centroid(
            keypoints: List<Keypoint>,
            confidenceThreshold: Float = DEFAULT_CONFIDENCE_THRESHOLD
        ): Keypoint {
            val confident = keypoints.filter { it.isConfident(confidenceThreshold) }
            if (confident.isEmpty()) return invalid()
            return Keypoint(
                x = confident.map { it.x }.average().toFloat(),
                y = confident.map { it.y }.average().toFloat(),
                confidence = confident.map { it.confidence }.average().toFloat(),
                id = -1
            )
        }
    }
}

/**
 * COCO 17-keypoint model index constants.
 *
 * These constants map human body landmarks to their integer indices as defined
 * by the COCO (Common Objects in Context) keypoint format, which is the standard
 * output format for most pose estimation models including MoveNet and PoseNet.
 *
 * ```
 *        0 (Nose)
 *       / \
 *      1   2 (Eyes)
 *     / \  / \
 *    3   4    (Ears)
 *      5---6  (Shoulders)
 *     /|   |\
 *    7 |   | 8  (Elbows)
 *    | |   | |
 *    9 |   | 10 (Wrists)
 *     11--12 (Hips)
 *     /     \
 *   13      14 (Knees)
 *   /         \
 *  15         16 (Ankles)
 * ```
 */
object CocoKeypoints {
    /** Nose landmark */
    const val NOSE: Int = 0

    /** Left eye landmark */
    const val LEFT_EYE: Int = 1

    /** Right eye landmark */
    const val RIGHT_EYE: Int = 2

    /** Left ear landmark */
    const val LEFT_EAR: Int = 3

    /** Right ear landmark */
    const val RIGHT_EAR: Int = 4

    /** Left shoulder landmark */
    const val LEFT_SHOULDER: Int = 5

    /** Right shoulder landmark */
    const val RIGHT_SHOULDER: Int = 6

    /** Left elbow landmark */
    const val LEFT_ELBOW: Int = 7

    /** Right elbow landmark */
    const val RIGHT_ELBOW: Int = 8

    /** Left wrist landmark */
    const val LEFT_WRIST: Int = 9

    /** Right wrist landmark */
    const val RIGHT_WRIST: Int = 10

    /** Left hip landmark */
    const val LEFT_HIP: Int = 11

    /** Right hip landmark */
    const val RIGHT_HIP: Int = 12

    /** Left knee landmark */
    const val LEFT_KNEE: Int = 13

    /** Right knee landmark */
    const val RIGHT_KNEE: Int = 14

    /** Left ankle landmark */
    const val LEFT_ANKLE: Int = 15

    /** Right ankle landmark */
    const val RIGHT_ANKLE: Int = 16

    /** Total number of keypoints in the COCO model. */
    const val KEYPOINT_COUNT: Int = 17

    /**
     * Returns a human-readable name for a given COCO keypoint index.
     *
     * @param index The COCO keypoint index (0–16).
     * @return The human-readable name, or "Unknown" for invalid indices.
     */
    fun nameOf(index: Int): String = when (index) {
        NOSE -> "Nose"
        LEFT_EYE -> "Left Eye"
        RIGHT_EYE -> "Right Eye"
        LEFT_EAR -> "Left Ear"
        RIGHT_EAR -> "Right Ear"
        LEFT_SHOULDER -> "Left Shoulder"
        RIGHT_SHOULDER -> "Right Shoulder"
        LEFT_ELBOW -> "Left Elbow"
        RIGHT_ELBOW -> "Right Elbow"
        LEFT_WRIST -> "Left Wrist"
        RIGHT_WRIST -> "Right Wrist"
        LEFT_HIP -> "Left Hip"
        RIGHT_HIP -> "Right Hip"
        LEFT_KNEE -> "Left Knee"
        RIGHT_KNEE -> "Right Knee"
        LEFT_ANKLE -> "Left Ankle"
        RIGHT_ANKLE -> "Right Ankle"
        else -> "Unknown"
    }

    /**
     * Checks whether all required keypoints for a given body region are
     * present with sufficient confidence.
     *
     * @param keypoints Full list of 17 keypoints.
     * @param indices The indices to check.
     * @param threshold Minimum confidence threshold.
     * @return True if all specified keypoints exceed the threshold.
     */
    fun areKeypointsConfident(
        keypoints: List<Keypoint>,
        indices: List<Int>,
        threshold: Float = Keypoint.DEFAULT_CONFIDENCE_THRESHOLD
    ): Boolean {
        if (keypoints.size < KEYPOINT_COUNT) return false
        return indices.all { idx ->
            idx in keypoints.indices && keypoints[idx].isConfident(threshold)
        }
    }
}

// ─── Extension Functions ─────────────────────────────────────────────────────

/**
 * Calculates the Euclidean distance between two keypoints.
 */
fun Keypoint.euclideanDistance(other: Keypoint): Float = distanceTo(other)

/**
 * Returns a vector from this keypoint to another as a Pair of (dx, dy).
 */
fun Keypoint.vectorTo(other: Keypoint): Pair<Float, Float> =
    Pair(other.x - x, other.y - y)

/**
 * Calculates the magnitude (length) of the vector from origin to this keypoint.
 */
fun Keypoint.magnitude(): Float = sqrt((x * x + y * y).toDouble()).toFloat()

/**
 * Checks whether this keypoint lies within a bounding box defined by
 * top-left and bottom-right corners.
 *
 * @param topLeftX Normalized x of the top-left corner.
 * @param topLeftY Normalized y of the top-left corner.
 * @param bottomRightX Normalized x of the bottom-right corner.
 * @param bottomRightY Normalized y of the bottom-right corner.
 * @return True if this keypoint is inside the bounding box.
 */
fun Keypoint.isInsideBoundingBox(
    topLeftX: Float,
    topLeftY: Float,
    bottomRightX: Float,
    bottomRightY: Float
): Boolean = x in topLeftX..bottomRightX && y in topLeftY..bottomRightY

package com.fitsense.rehabcoach.domain.analysis

import com.fitsense.rehabcoach.domain.models.CocoKeypoints
import com.fitsense.rehabcoach.domain.models.Keypoint
import kotlin.math.max
import kotlin.math.min

/**
 * Temporal filter for pose landmarks.
 *
 * The pose model can jitter a few pixels each frame even when the user is still.
 * This filter keeps landmarks stable with an adaptive low-pass filter, a small
 * dead zone, and short confidence-based holding when a landmark briefly drops.
 */
class KeypointStabilizer(
    private val confidenceThreshold: Float = 0.25f,
    private val minAlpha: Float = 0.16f,
    private val maxAlpha: Float = 0.44f,
    private val deadZone: Float = 0.004f,
    private val maxSingleFrameJump: Float = 0.18f,
    private val holdFrames: Int = 8
) {
    private data class Track(
        var keypoint: Keypoint = Keypoint.invalid(),
        var hasValue: Boolean = false,
        var missedFrames: Int = 0
    )

    private val tracks = Array(CocoKeypoints.KEYPOINT_COUNT) { Track() }

    fun stabilize(rawKeypoints: List<Keypoint>): List<Keypoint> {
        val byId = rawKeypoints.associateBy { it.id }

        return List(CocoKeypoints.KEYPOINT_COUNT) { id ->
            val incoming = byId[id] ?: rawKeypoints.getOrNull(id)?.copy(id = id)
            stabilizePoint(id, incoming)
        }
    }

    fun reset() {
        tracks.forEach { track ->
            track.keypoint = Keypoint.invalid()
            track.hasValue = false
            track.missedFrames = 0
        }
    }

    private fun stabilizePoint(id: Int, incoming: Keypoint?): Keypoint {
        val track = tracks[id]
        if (incoming == null || !incoming.isUsable()) {
            return holdOrInvalidate(id, track)
        }

        if (!track.hasValue) {
            track.keypoint = incoming.copy(id = id)
            track.hasValue = true
            track.missedFrames = 0
            return track.keypoint
        }

        val previous = track.keypoint
        val distance = previous.distanceTo(incoming)
        val alpha = adaptiveAlpha(incoming.confidence, distance)
        val nextX = if (distance < deadZone) previous.x else previous.x + (incoming.x - previous.x) * alpha
        val nextY = if (distance < deadZone) previous.y else previous.y + (incoming.y - previous.y) * alpha
        val nextConfidence = max(incoming.confidence, previous.confidence * 0.92f)

        track.keypoint = Keypoint(
            x = nextX.coerceIn(0f, 1f),
            y = nextY.coerceIn(0f, 1f),
            confidence = nextConfidence.coerceIn(0f, 1f),
            id = id
        )
        track.missedFrames = 0
        return track.keypoint
    }

    private fun holdOrInvalidate(id: Int, track: Track): Keypoint {
        if (!track.hasValue) return Keypoint.invalid(id)

        track.missedFrames += 1
        if (track.missedFrames > holdFrames) {
            track.hasValue = false
            track.keypoint = Keypoint.invalid(id)
            return track.keypoint
        }

        track.keypoint = track.keypoint.copy(
            confidence = (track.keypoint.confidence * 0.78f).coerceAtLeast(0f),
            id = id
        )
        return track.keypoint
    }

    private fun adaptiveAlpha(confidence: Float, distance: Float): Float {
        val confidenceWeight = ((confidence - confidenceThreshold) / (1f - confidenceThreshold))
            .coerceIn(0f, 1f)
        val baseAlpha = minAlpha + (maxAlpha - minAlpha) * confidenceWeight

        return if (distance > maxSingleFrameJump && confidence < 0.7f) {
            min(baseAlpha, 0.12f)
        } else {
            baseAlpha
        }
    }

    private fun Keypoint.isUsable(): Boolean {
        return confidence >= confidenceThreshold && (x > 0.001f || y > 0.001f)
    }
}

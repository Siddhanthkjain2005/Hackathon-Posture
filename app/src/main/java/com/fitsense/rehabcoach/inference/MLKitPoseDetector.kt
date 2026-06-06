package com.fitsense.rehabcoach.inference

import android.graphics.Bitmap
import android.media.Image
import androidx.camera.core.ImageProxy
import com.fitsense.rehabcoach.domain.models.Keypoint
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.pose.PoseDetection
import com.google.mlkit.vision.pose.PoseDetector
import com.google.mlkit.vision.pose.PoseLandmark
import com.google.mlkit.vision.pose.accurate.AccuratePoseDetectorOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import com.google.android.gms.tasks.Task

/**
 * ML Kit-based pose detector used as a fallback when the Qualcomm SNPE/NPU
 * runtime is not available. Provides real-time 17-keypoint COCO pose estimation
 * using Google's on-device ML Kit Pose Detection API.
 *
 * This runs entirely on-device (CPU/GPU) and works on any Android device ≥ API 21.
 */
class MLKitPoseDetector {

    private val detector: PoseDetector

    init {
        val options = AccuratePoseDetectorOptions.Builder()
            .setDetectorMode(AccuratePoseDetectorOptions.STREAM_MODE)
            .build()
        detector = PoseDetection.getClient(options)
    }

    /**
     * Process a CameraX ImageProxy and return COCO 17-keypoint list.
     * Coordinates are normalized to [0, 1] relative to image dimensions.
     *
     * @param imageProxy The CameraX image frame.
     * @return List of 17 COCO keypoints with normalized coordinates, or empty if no pose detected.
     */
    @androidx.annotation.OptIn(androidx.camera.core.ExperimentalGetImage::class)
    suspend fun processImageProxy(imageProxy: ImageProxy): List<Keypoint> {
        val mediaImage: Image = imageProxy.image ?: return emptyList()
        val inputImage = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)

        return processInputImage(inputImage)
    }

    suspend fun processRgbFrame(rgbData: FloatArray, width: Int, height: Int): List<Keypoint> {
        if (width <= 0 || height <= 0 || rgbData.size < width * height * 3) return emptyList()

        val pixels = IntArray(width * height)
        var rgbIndex = 0
        for (pixelIndex in pixels.indices) {
            val r = rgbData[rgbIndex++].toInt().coerceIn(0, 255)
            val g = rgbData[rgbIndex++].toInt().coerceIn(0, 255)
            val b = rgbData[rgbIndex++].toInt().coerceIn(0, 255)
            pixels[pixelIndex] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }

        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bitmap.setPixels(pixels, 0, width, 0, 0, width, height)
        return processInputImage(InputImage.fromBitmap(bitmap, 0))
    }

    private suspend fun processInputImage(inputImage: InputImage): List<Keypoint> {
        return try {
            val pose = detector.process(inputImage).await()
            val allLandmarks = pose.allPoseLandmarks
            if (allLandmarks.isEmpty()) return emptyList()

            val width = inputImage.width.toFloat()
            val height = inputImage.height.toFloat()

            // Map ML Kit's PoseLandmark types to COCO 17-keypoint indices
            ML_KIT_TO_COCO_MAP.map { (cocoIdx, mlkitType) ->
                val landmark = pose.getPoseLandmark(mlkitType)
                if (landmark != null) {
                    Keypoint(
                        x = landmark.position.x / width,
                        y = landmark.position.y / height,
                        confidence = landmark.inFrameLikelihood,
                        id = cocoIdx
                    )
                } else {
                    Keypoint.invalid(cocoIdx)
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
            emptyList()
        }
    }

    fun close() {
        detector.close()
    }

    companion object {
        /**
         * Mapping from COCO 17-keypoint indices to ML Kit PoseLandmark types.
         * ML Kit provides 33 landmarks (BlazePose); we extract the 17 that match COCO format.
         */
        private val ML_KIT_TO_COCO_MAP: List<Pair<Int, Int>> = listOf(
            0 to PoseLandmark.NOSE,
            1 to PoseLandmark.LEFT_EYE,
            2 to PoseLandmark.RIGHT_EYE,
            3 to PoseLandmark.LEFT_EAR,
            4 to PoseLandmark.RIGHT_EAR,
            5 to PoseLandmark.LEFT_SHOULDER,
            6 to PoseLandmark.RIGHT_SHOULDER,
            7 to PoseLandmark.LEFT_ELBOW,
            8 to PoseLandmark.RIGHT_ELBOW,
            9 to PoseLandmark.LEFT_WRIST,
            10 to PoseLandmark.RIGHT_WRIST,
            11 to PoseLandmark.LEFT_HIP,
            12 to PoseLandmark.RIGHT_HIP,
            13 to PoseLandmark.LEFT_KNEE,
            14 to PoseLandmark.RIGHT_KNEE,
            15 to PoseLandmark.LEFT_ANKLE,
            16 to PoseLandmark.RIGHT_ANKLE
        )
    }
}

suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { cont ->
    addOnCompleteListener { task ->
        if (task.isSuccessful) {
            cont.resume(task.result)
        } else {
            cont.resumeWithException(task.exception ?: RuntimeException("Task failed without exception"))
        }
    }
}

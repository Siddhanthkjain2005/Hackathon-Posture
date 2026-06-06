package com.fitsense.rehabcoach.inference

import android.content.Context
import com.fitsense.rehabcoach.domain.models.ExerciseType
import com.fitsense.rehabcoach.domain.models.Keypoint
import java.io.File
import java.io.FileOutputStream

/**
 * Main JNI bridge to native SNPE inference.
 * Manages model lifecycle and provides Kotlin API for the inference pipeline.
 */
class InferenceManager {

    companion object {
        private var isNativeLibLoaded = false
        init {
            try {
                System.loadLibrary("fitsense_native")
                isNativeLibLoaded = true
            } catch (e: UnsatisfiedLinkError) {
                // Native library not found or failed to load (e.g. running on non-Qualcomm emulator / missing dynamic libs)
                isNativeLibLoaded = false
            } catch (e: Exception) {
                isNativeLibLoaded = false
            }
        }
        private const val DETECTOR_NPU_MODEL = "yolonas_s_quantized.dlc"
        private const val POSE_NPU_MODEL = "hrnet_w32_quantized.dlc"
        private const val DETECTOR_CPU_MODEL = "yolonas_s.dlc"
        private const val POSE_CPU_MODEL = "hrnet_w32.dlc"
        private val DSP_SKEL_ASSETS = listOf(
            "libQairtHtpV68Skel.so",
            "libQairtHtpV69Skel.so",
            "libQairtHtpV73Skel.so",
            "libQairtHtpV75Skel.so",
            "libQairtHtpV79Skel.so",
            "libQairtHtpV81Skel.so",
            "libQnnHtpV68Skel.so",
            "libQnnHtpV69Skel.so",
            "libQnnHtpV73Skel.so",
            "libQnnHtpV75Skel.so",
            "libQnnHtpV79Skel.so",
            "libQnnHtpV81Skel.so",
            "libSnpeHtpV68Skel.so",
            "libSnpeHtpV69Skel.so",
            "libSnpeHtpV73Skel.so",
            "libSnpeHtpV75Skel.so",
            "libSnpeHtpV79Skel.so",
            "libSnpeHtpV81Skel.so"
        )
    }

    // JNI declarations
    private external fun nativeInitModels(detectorPath: String, posePath: String, runtime: String): Boolean
    private external fun nativeSetAdspLibraryPath(nativeLibPath: String): Boolean
    private external fun nativeGetRuntimeDiagnostics(nativeLibPath: String): String
    private external fun nativeProcessFrame(rgbData: FloatArray, width: Int, height: Int): FloatArray
    private external fun nativeGetLatencies(): FloatArray
    private external fun nativeRunBenchmark(runtime: String, iterations: Int): FloatArray
    private external fun nativeGetRuntimeName(): String
    private external fun nativeAnalyzeKeypoints(keypointData: FloatArray, personCount: Int): String
    private external fun nativeResetAnalyzer()
    private external fun nativeSetAnalyzerGoalMode(goalMode: Int)
    private external fun nativeSetAnalyzerExerciseMode(exerciseId: Int)
    private external fun nativeRelease()

    private var isInitialized = false
    private var initializedRuntime: String? = null
    private var lastRuntimeDiagnostics: String = ""

    fun isNativeLoaded(): Boolean = isNativeLibLoaded
    fun isNativeReady(): Boolean = isNativeLibLoaded && isInitialized
    @Synchronized
    fun initModels(context: Context, runtime: String = "NPU"): Boolean {
        if (!isNativeLibLoaded) return false
        val nativeRuntime = runtime.toZipRuntimeChar()
        val requiresNpu = nativeRuntime == "D"
        if (isInitialized) {
            if (initializedRuntime == nativeRuntime && (!requiresNpu || isUsingNpuRuntime())) return true
            release()
        }
        val npuLibraryPath = if (requiresNpu) prepareNpuLibraryPath(context) ?: return false else null
        if (requiresNpu) {
            lastRuntimeDiagnostics = getRuntimeDiagnostics(npuLibraryPath ?: context.applicationInfo.nativeLibraryDir)
        } else {
            lastRuntimeDiagnostics = ""
        }
        if (requiresNpu && !nativeSetAdspLibraryPath(npuLibraryPath ?: context.applicationInfo.nativeLibraryDir)) {
            return false
        }
        val detectorModel = if (requiresNpu) DETECTOR_NPU_MODEL else DETECTOR_CPU_MODEL
        val poseModel = if (requiresNpu) POSE_NPU_MODEL else POSE_CPU_MODEL
        val detPath = copyAssetToFile(context, detectorModel)
        val posePath = copyAssetToFile(context, poseModel)
        if (detPath == null || posePath == null) return false
        val initialized = nativeInitModels(detPath, posePath, nativeRuntime)
        isInitialized = initialized
        initializedRuntime = if (initialized) nativeRuntime else null
        if (!initialized) {
            try {
                nativeRelease()
            } catch (e: Exception) {
                e.printStackTrace()
            }
            return false
        }
        if (requiresNpu && initialized && !isUsingNpuRuntime()) {
            release()
            return false
        }
        return isInitialized
    }

    /**
     * Process a single camera frame through the full NPU pipeline.
     * @param rgbData Flat RGB pixel array [H*W*3], values in [0, 255]
     * @param width Frame width
     * @param height Frame height
     * @return List of 17 COCO keypoints, or empty list if no person detected
     */
    fun processFrame(rgbData: FloatArray, width: Int, height: Int): List<Keypoint> {
        if (!isNativeLibLoaded || !isInitialized) return emptyList()
        val result = nativeProcessFrame(rgbData, width, height)
        if (result.isEmpty()) return emptyList()
        return parseKeypoints(result)
    }

    /**
     * Get latencies from the last frame processing.
     * @return Triple of (detectorMs, poseMs, totalMs)
     */
    fun getLatencies(): Triple<Float, Float, Float> {
        if (!isNativeLibLoaded || !isInitialized) return Triple(0f, 0f, 0f)
        val lat = nativeGetLatencies()
        return Triple(lat[0], lat[1], lat[2])
    }

    /**
     * Run a full benchmark on the specified runtime.
     * @return BenchmarkResult with timing statistics
     */
    fun runBenchmark(runtime: String, iterations: Int = 50): BenchmarkResult {
        if (!isNativeLibLoaded || !isInitialized) return BenchmarkResult.EMPTY
        val data = nativeRunBenchmark(runtime, iterations)
        return BenchmarkResult(
            runtime = runtime,
            detectorAvgMs = data[0], detectorFps = data[1],
            detectorMinMs = data[2], detectorMaxMs = data[3], detectorP95Ms = data[4],
            poseAvgMs = data[5], poseFps = data[6],
            poseMinMs = data[7], poseMaxMs = data[8], poseP95Ms = data[9]
        )
    }

    fun getRuntimeName(): String = if (isNativeLibLoaded && isInitialized) nativeGetRuntimeName() else "Not initialized (Simulator/Fallback Mode)"

    fun getRuntimeDiagnostics(context: Context): String {
        if (!isNativeLibLoaded) return "Native SNPE library is unavailable"
        val libraryPath = prepareNpuLibraryPath(context) ?: context.applicationInfo.nativeLibraryDir
        return getRuntimeDiagnostics(libraryPath)
    }

    private fun getRuntimeDiagnostics(nativeLibPath: String): String {
        return try {
            nativeGetRuntimeDiagnostics(nativeLibPath)
        } catch (e: Exception) {
            "Runtime diagnostics failed: ${e.message ?: e.javaClass.simpleName}"
        }
    }

    fun getLastRuntimeDiagnostics(): String = lastRuntimeDiagnostics

    fun isUsingNpuRuntime(): Boolean {
        if (!isNativeLibLoaded || !isInitialized) return false
        return runtimeNameIsNpu(nativeGetRuntimeName())
    }

    fun resetAnalyzer() {
        if (isNativeLibLoaded) nativeResetAnalyzer()
    }

    fun setAnalyzerGoalMode(goalMode: AnalyzerGoalMode) {
        if (isNativeLibLoaded) nativeSetAnalyzerGoalMode(goalMode.id)
    }

    fun setAnalyzerExerciseMode(exerciseType: ExerciseType?) {
        if (!isNativeLibLoaded) return
        nativeSetAnalyzerExerciseMode(exerciseType.toAnalyzerId())
    }

    fun analyzeKeypoints(
        keypoints: List<Keypoint>,
        personCount: Int = if (keypoints.isEmpty()) 0 else 1
    ): ExerciseAnalysisResult {
        if (!isNativeLibLoaded) return ExerciseAnalysisResult.EMPTY
        val flatKeypoints = FloatArray(17 * 3)
        for (index in 0 until minOf(17, keypoints.size)) {
            val offset = index * 3
            val keypoint = keypoints[index]
            flatKeypoints[offset] = keypoint.x
            flatKeypoints[offset + 1] = keypoint.y
            flatKeypoints[offset + 2] = keypoint.confidence
        }
        return ExerciseAnalysisResult.fromNative(nativeAnalyzeKeypoints(flatKeypoints, personCount))
    }

    @Synchronized
    fun release() {
        if (isNativeLibLoaded && isInitialized) {
            nativeRelease()
            isInitialized = false
            initializedRuntime = null
        }
    }

    private fun runtimeNameIsNpu(runtimeName: String): Boolean {
        val normalized = runtimeName.uppercase()
        return normalized.contains("NPU") ||
            normalized.contains("HEXAGON") ||
            normalized.contains("DSP") ||
            normalized.contains("HTP")
    }

    private fun String.toZipRuntimeChar(): String {
        return when (uppercase()) {
            "NPU", "DSP", "HTP", "D" -> "D"
            "GPU", "G" -> "G"
            else -> "C"
        }
    }

    /** Parse flat keypoint array [x0,y0,c0, x1,y1,c1, ...] into Keypoint list */
    private fun parseKeypoints(data: FloatArray): List<Keypoint> {
        val keypoints = mutableListOf<Keypoint>()
        for (i in 0 until 17) {
            val offset = i * 3
            if (offset + 2 < data.size) {
                keypoints.add(Keypoint(
                    x = data[offset],
                    y = data[offset + 1],
                    confidence = data[offset + 2],
                    id = i
                ))
            }
        }
        return keypoints
    }

    /** Copy a model file from assets to internal storage (DLC files can't be read directly from assets) */
    private fun copyAssetToFile(context: Context, assetName: String): String? {
        return try {
            val outFile = File(context.filesDir, assetName)
            if (outFile.exists() && outFile.length() > 0) return outFile.absolutePath
            context.assets.open(assetName).use { input ->
                FileOutputStream(outFile).use { output ->
                    input.copyTo(output)
                }
            }
            outFile.absolutePath
        } catch (e: Exception) {
            null
        }
    }

    private fun prepareNpuLibraryPath(context: Context): String? {
        val dspDir = copyDspSkelAssets(context) ?: return null
        return "${context.applicationInfo.nativeLibraryDir};$dspDir"
    }

    private fun copyDspSkelAssets(context: Context): String? {
        return try {
            val dspDir = File(context.filesDir, "snpe_dsp")
            if (!dspDir.exists() && !dspDir.mkdirs()) return null
            context.filesDir.setReadable(true, false)
            context.filesDir.setExecutable(true, false)
            dspDir.setReadable(true, false)
            dspDir.setExecutable(true, false)
            DSP_SKEL_ASSETS.forEach { assetName ->
                val outFile = File(dspDir, assetName)
                if (!outFile.exists() || outFile.length() < 1_000_000L) {
                    context.assets.open("snpe_dsp/$assetName").use { input ->
                        FileOutputStream(outFile).use { output ->
                            input.copyTo(output)
                        }
                    }
                }
                outFile.setReadable(true, false)
                outFile.setExecutable(true, false)
            }
            dspDir.absolutePath
        } catch (e: Exception) {
            null
        }
    }
}

enum class AnalyzerGoalMode(val id: Int) {
    STRENGTH(0),
    MOBILITY(1),
    REHAB(2)
}

data class ExerciseAnalysisResult(
    val exerciseId: Int,
    val stageId: Int,
    val repCount: Int,
    val goodReps: Int,
    val badReps: Int,
    val formScore: Float,
    val rangeOfMotionScore: Float,
    val stabilityScore: Float,
    val tempoScore: Float,
    val warningCode: Int,
    val personCount: Int,
    val goalMode: Int,
    val exerciseName: String,
    val stageName: String,
    val feedback: String
) {
    companion object {
        val EMPTY = ExerciseAnalysisResult(
            exerciseId = 0,
            stageId = 0,
            repCount = 0,
            goodReps = 0,
            badReps = 0,
            formScore = 0f,
            rangeOfMotionScore = 0f,
            stabilityScore = 0f,
            tempoScore = 0f,
            warningCode = 1,
            personCount = 0,
            goalMode = AnalyzerGoalMode.REHAB.id,
            exerciseName = "Idle",
            stageName = "Ready",
            feedback = "Person not visible"
        )

        fun fromNative(value: String): ExerciseAnalysisResult {
            val fields = value.split('\t')
            return ExerciseAnalysisResult(
                exerciseId = fields.getOrNull(0)?.toIntOrNull() ?: EMPTY.exerciseId,
                stageId = fields.getOrNull(1)?.toIntOrNull() ?: EMPTY.stageId,
                repCount = fields.getOrNull(2)?.toIntOrNull() ?: EMPTY.repCount,
                goodReps = fields.getOrNull(3)?.toIntOrNull() ?: EMPTY.goodReps,
                badReps = fields.getOrNull(4)?.toIntOrNull() ?: EMPTY.badReps,
                formScore = fields.getOrNull(5)?.toFloatOrNull() ?: EMPTY.formScore,
                rangeOfMotionScore = fields.getOrNull(6)?.toFloatOrNull() ?: EMPTY.rangeOfMotionScore,
                stabilityScore = fields.getOrNull(7)?.toFloatOrNull() ?: EMPTY.stabilityScore,
                tempoScore = fields.getOrNull(8)?.toFloatOrNull() ?: EMPTY.tempoScore,
                warningCode = fields.getOrNull(9)?.toIntOrNull() ?: EMPTY.warningCode,
                personCount = fields.getOrNull(10)?.toIntOrNull() ?: EMPTY.personCount,
                goalMode = fields.getOrNull(11)?.toIntOrNull() ?: EMPTY.goalMode,
                exerciseName = fields.getOrNull(12).orEmpty().ifBlank { EMPTY.exerciseName },
                stageName = fields.getOrNull(13).orEmpty().ifBlank { EMPTY.stageName },
                feedback = fields.getOrNull(14).orEmpty().ifBlank { EMPTY.feedback }
            )
        }
    }
}

private fun ExerciseType?.toAnalyzerId(): Int {
    return when (this) {
        ExerciseType.BICEP_CURL -> 1
        ExerciseType.SHOULDER_RAISE -> 2
        ExerciseType.SQUAT -> 3
        ExerciseType.ARM_STRETCH -> 4
        null -> 0
        else -> 0
    }
}

/**
 * Benchmark results for CPU/GPU/NPU comparison.
 */
data class BenchmarkResult(
    val runtime: String = "",
    val detectorAvgMs: Float = 0f, val detectorFps: Float = 0f,
    val detectorMinMs: Float = 0f, val detectorMaxMs: Float = 0f, val detectorP95Ms: Float = 0f,
    val poseAvgMs: Float = 0f, val poseFps: Float = 0f,
    val poseMinMs: Float = 0f, val poseMaxMs: Float = 0f, val poseP95Ms: Float = 0f
) {
    val totalAvgMs: Float get() = detectorAvgMs + poseAvgMs
    val combinedFps: Float get() = if (totalAvgMs > 0) 1000f / totalAvgMs else 0f

    companion object {
        val EMPTY = BenchmarkResult()
    }
}

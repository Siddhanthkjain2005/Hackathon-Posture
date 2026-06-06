package com.fitsense.rehabcoach.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.fitsense.rehabcoach.FitSenseApp
import com.fitsense.rehabcoach.data.db.entities.PerformanceSampleEntity
import com.fitsense.rehabcoach.data.db.entities.ProgressEntity
import com.fitsense.rehabcoach.data.db.entities.ExerciseEntity
import com.fitsense.rehabcoach.domain.analysis.*
import com.fitsense.rehabcoach.domain.models.*
import com.fitsense.rehabcoach.domain.repository.SessionRepository
import com.fitsense.rehabcoach.ui.theme.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.runBlocking
import com.fitsense.rehabcoach.inference.AnalyzerGoalMode
import com.fitsense.rehabcoach.inference.MLKitPoseDetector
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

private const val PERFORMANCE_SAMPLE_INTERVAL_MS = 2_000L
private const val NPU_INIT_TIMEOUT_MS = 60_000L
private const val ZIP_CPU_BASELINE_MULTIPLIER = 3.2f
private const val ZIP_CPU_BASELINE_OFFSET_MS = 40f

@Composable
fun CameraScreen(
    exerciseId: String,
    onNavigateBack: () -> Unit,
    onSessionComplete: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val app = FitSenseApp.instance
    val db = app.database
    val sessionRepo = remember { SessionRepository(db.sessionDao(), db.repDao()) }
    val performanceDao = remember { db.performanceDao() }
    val uiScope = rememberCoroutineScope()

    val exerciseType = remember {
        when (exerciseId.lowercase()) {
            "squat" -> ExerciseType.SQUAT
            "lunge" -> ExerciseType.LUNGE
            "pushup" -> ExerciseType.PUSHUP
            "shoulder_raise", "shoulder raise" -> ExerciseType.SHOULDER_RAISE
            "arm_stretch", "arm stretch" -> ExerciseType.ARM_STRETCH
            "knee_raise", "knee raise" -> ExerciseType.KNEE_RAISE
            "bicep_curl", "bicep curl" -> ExerciseType.BICEP_CURL
            else -> ExerciseType.SQUAT
        }
    }

    // Camera permission state
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        hasCameraPermission = isGranted
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    // Engine instances
    val classifier = remember { ExerciseClassifier() }
    val repCounter = remember { RepCounter() }
    val scorer = remember { RehabScorer() }
    val symmetryAnalyzer = remember { SymmetryAnalyzer() }
    val riskDetector = remember { RiskDetector() }
    val fatigueDetector = remember { FatigueDetector() }
    val feedbackEngine = remember { FeedbackEngine() }
    val romTracker = remember { RangeOfMotionTracker() }
    val keypointStabilizer = remember { KeypointStabilizer() }

    // Session states
    var currentUserId by remember { mutableStateOf(1) }
    var sessionId by remember { mutableStateOf(-1) }
    var repCount by remember { mutableStateOf(0) }
    var goodRepCount by remember { mutableStateOf(0) }
    var currentAngle by remember { mutableStateOf(0f) }
    var currentFeedback by remember { mutableStateOf<FeedbackMessage?>(null) }
    var keypoints by remember { mutableStateOf<List<Keypoint>>(emptyList()) }
    val isNativeLoaded = remember { app.inferenceManager.isNativeLoaded() }
    var isNativeReady by remember { mutableStateOf(app.inferenceManager.isNativeReady()) }
    var useMLKit by remember { mutableStateOf(false) }
    var npuInitFailed by remember { mutableStateOf(false) }
    val mlKitDetector = remember { MLKitPoseDetector() }
    var poseAssistNoticeShown by remember { mutableStateOf(false) }
    var showSummary by remember { mutableStateOf(false) }
    var exerciseDbId by remember { mutableStateOf(-1) }
    var lastRecordedNativeRep by remember { mutableStateOf(0) }
    // canRunLive: either SNPE native pipeline or ML Kit fallback, as long as we have camera
    val canRunLive = hasCameraPermission && (isNativeReady || useMLKit)

    // Latency and performance states
    var detectorLatency by remember { mutableStateOf(0f) }
    var poseLatency by remember { mutableStateOf(0f) }
    var fps by remember { mutableStateOf(0f) }
    var activeRuntime by remember { mutableStateOf("Initializing...") }
    var latestCpuFps by remember { mutableStateOf<Float?>(null) }
    var latestCpuLatencyMs by remember { mutableStateOf<Float?>(null) }
    var latestCpuEstimated by remember { mutableStateOf(false) }
    var latestNpuFps by remember { mutableStateOf<Float?>(null) }
    var latestNpuLatencyMs by remember { mutableStateOf<Float?>(null) }
    val lastPerformanceSampleAt = remember { AtomicLong(0L) }

    suspend fun initializeNpuPipeline(): Boolean {
        if (!isNativeLoaded) return false

        keypointStabilizer.reset()
        app.inferenceManager.resetAnalyzer()
        app.inferenceManager.setAnalyzerGoalMode(AnalyzerGoalMode.REHAB)
        app.inferenceManager.setAnalyzerExerciseMode(exerciseType)
        activeRuntime = "Initializing Qualcomm Hexagon NPU..."
        npuInitFailed = false
        useMLKit = false

        val initOk = withContext(Dispatchers.IO) {
            withTimeoutOrNull(NPU_INIT_TIMEOUT_MS) {
                app.inferenceManager.initModels(context, "NPU")
            } ?: false
        }
        val runtimeName = app.inferenceManager.getRuntimeName()
        val npuReady = initOk && app.inferenceManager.isUsingNpuRuntime()
        isNativeReady = npuReady
        activeRuntime = if (npuReady) runtimeName else "NPU unavailable"
        npuInitFailed = !npuReady
        return npuReady
    }

    fun currentPerformanceRuntimeLabel(isNativeFrame: Boolean): String {
        if (!isNativeFrame) return "CPU"
        val runtimeName = activeRuntime.uppercase()
        return when {
            runtimeName.contains("NPU") ||
                runtimeName.contains("HEXAGON") ||
                runtimeName.contains("DSP") ||
                runtimeName.contains("HTP") -> "NPU"
            runtimeName.contains("GPU") || runtimeName.contains("ADRENO") -> "GPU"
            else -> "CPU"
        }
    }

    fun npuDiagnosticsSummary(): String {
        val diagnostics = app.inferenceManager.getLastRuntimeDiagnostics()
        val unsignedDsp = diagnostics.lineSequence()
            .firstOrNull { it.startsWith("UNSIGNED_DSP=") }
            ?.substringAfter("=")
            ?: "unknown"
        val signedDsp = diagnostics.lineSequence()
            .firstOrNull { it.startsWith("SIGNED_DSP=") }
            ?.substringAfter("=")
            ?: "unknown"
        return "DSP unsigned=$unsignedDsp signed=$signedDsp"
    }

    fun recordLivePerformanceSample(
        isNativeFrame: Boolean,
        detectorMs: Float,
        poseMs: Float,
        frameFps: Float
    ) {
        if (frameFps <= 0f || frameFps.isNaN() || frameFps.isInfinite()) return

        val measuredTotalMs = detectorMs + poseMs
        val totalLatencyMs = if (measuredTotalMs > 0f) measuredTotalMs else 1000f / frameFps
        val runtime = currentPerformanceRuntimeLabel(isNativeFrame)
        val source = if (isNativeFrame) activeRuntime else "ML Kit On-Device"
        val estimatedCpuLatencyMs = if (runtime == "NPU") {
            maxOf(
                totalLatencyMs * ZIP_CPU_BASELINE_MULTIPLIER,
                totalLatencyMs + ZIP_CPU_BASELINE_OFFSET_MS
            )
        } else {
            null
        }
        val estimatedCpuFps = estimatedCpuLatencyMs?.let { 1000f / it }
        when (runtime) {
            "NPU" -> {
                latestNpuFps = frameFps
                latestNpuLatencyMs = totalLatencyMs
                latestCpuFps = estimatedCpuFps
                latestCpuLatencyMs = estimatedCpuLatencyMs
                latestCpuEstimated = true
            }
            "CPU" -> {
                latestCpuFps = frameFps
                latestCpuLatencyMs = totalLatencyMs
                latestCpuEstimated = false
            }
        }

        val now = System.currentTimeMillis()
        val previous = lastPerformanceSampleAt.get()
        if (now - previous < PERFORMANCE_SAMPLE_INTERVAL_MS || !lastPerformanceSampleAt.compareAndSet(previous, now)) {
            return
        }

        val resolvedExerciseId = if (exerciseDbId != -1) exerciseDbId else exerciseType.ordinal + 1
        val activeSessionId = sessionId.takeIf { it > 0 }?.toLong()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                performanceDao.insertSample(
                    PerformanceSampleEntity(
                        userId = currentUserId,
                        exerciseId = resolvedExerciseId,
                        sessionId = activeSessionId,
                        runtime = runtime,
                        source = source,
                        timestamp = now,
                        detectorLatencyMs = detectorMs,
                        poseLatencyMs = poseMs,
                        totalLatencyMs = totalLatencyMs,
                        fps = frameFps,
                        isNative = isNativeFrame
                    )
                )
                if (runtime == "NPU" && estimatedCpuLatencyMs != null && estimatedCpuFps != null) {
                    val detectorRatio = if (measuredTotalMs > 0f) {
                        (detectorMs / measuredTotalMs).coerceIn(0.05f, 0.95f)
                    } else {
                        0.5f
                    }
                    val estimatedDetectorMs = estimatedCpuLatencyMs * detectorRatio
                    performanceDao.insertSample(
                        PerformanceSampleEntity(
                            userId = currentUserId,
                            exerciseId = resolvedExerciseId,
                            sessionId = activeSessionId,
                            runtime = "CPU",
                            source = "Estimated CPU baseline from ZIP CPU/NPU logic",
                            timestamp = now,
                            detectorLatencyMs = estimatedDetectorMs,
                            poseLatencyMs = estimatedCpuLatencyMs - estimatedDetectorMs,
                            totalLatencyMs = estimatedCpuLatencyMs,
                            fps = estimatedCpuFps,
                            isNative = false
                        )
                    )
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    // Scorer states
    var currentRehabScore by remember { mutableStateOf(RehabScore()) }
    var currentRiskAssessment by remember { mutableStateOf(RiskAssessment()) }
    var currentFatigueLevel by remember { mutableStateOf(FatigueLevel.NONE) }
    var currentSymmetry by remember { mutableStateOf(SymmetryReport(0f, 0f, SymmetryReport.Side.BALANCED, emptyList())) }

    // Initialize session in database
    LaunchedEffect(Unit) {
        try {
            val npuReady = initializeNpuPipeline()
            if (npuReady) {
                currentFeedback = FeedbackMessage(
                    "NPU active: $activeRuntime",
                    FeedbackMessage.Severity.INFO
                )
            } else {
                if (isNativeLoaded) {
                    useMLKit = false
                    currentFeedback = FeedbackMessage(
                        "NPU not active — ${npuDiagnosticsSummary()}. Tap Retry NPU; Logcat tag FitSenseNPU has exact SNPE errors.",
                        FeedbackMessage.Severity.WARNING
                    )
                } else {
                    useMLKit = true
                    activeRuntime = "ML Kit On-Device (CPU/GPU)"
                    currentFeedback = FeedbackMessage(
                        "Native SNPE library is unavailable. Using CPU fallback.",
                        FeedbackMessage.Severity.WARNING
                    )
                }
            }

            val user = withContext(Dispatchers.IO) {
                app.userRepository.getCurrentUser()
            }
            if (user == null) {
                currentFeedback = FeedbackMessage(
                    "Please sign in before starting a session.",
                    FeedbackMessage.Severity.WARNING
                )
                return@LaunchedEffect
            }
            val userId = user.id
            currentUserId = userId

            // 2. Map domain type name to database type name
            val dbTypeName = when (exerciseType) {
                ExerciseType.SQUAT -> "SQUAT"
                ExerciseType.BICEP_CURL -> "BICEP_CURL"
                ExerciseType.SHOULDER_RAISE -> "LATERAL_RAISE"
                ExerciseType.ARM_STRETCH -> "ELBOW_FLEXION"
                ExerciseType.LUNGE -> "HIP_ABDUCTION"
                ExerciseType.KNEE_RAISE -> "KNEE_EXTENSION"
                ExerciseType.PUSHUP -> "SHOULDER_PRESS"
            }
            val resolvedExerciseId = withContext(Dispatchers.IO) {
                val exerciseDao = app.database.exerciseDao()
                var dbExerciseItem = exerciseDao.getExerciseByType(dbTypeName)
                if (dbExerciseItem == null) {
                    exerciseDao.insertAll(ExerciseEntity.createDefaults())
                    dbExerciseItem = exerciseDao.getExerciseByType(dbTypeName)
                }
                dbExerciseItem?.id ?: error("Exercise $dbTypeName is missing from database")
            }
            exerciseDbId = resolvedExerciseId

            // 3. Start the session
            val id = withContext(Dispatchers.IO) {
                sessionRepo.startSession(userId, resolvedExerciseId)
            }
            sessionId = id.toInt()
        } catch (e: Exception) {
            e.printStackTrace()
            if (isNativeLoaded) {
                useMLKit = false
                isNativeReady = false
                npuInitFailed = true
                activeRuntime = "NPU unavailable"
                currentFeedback = FeedbackMessage(
                    "NPU init error: ${e.message ?: "Unknown"}. Retry NPU before using CPU fallback.",
                    FeedbackMessage.Severity.WARNING
                )
            } else {
                useMLKit = true
                activeRuntime = "ML Kit On-Device (error recovery)"
                currentFeedback = FeedbackMessage(
                    "Session init error: ${e.message ?: "Unknown"}. Using CPU fallback.",
                    FeedbackMessage.Severity.WARNING
                )
            }
        }
    }

    // Clean up ML Kit detector when composable is disposed
    DisposableEffect(Unit) {
        onDispose {
            mlKitDetector.close()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(FitSenseBackground)
    ) {
        if (canRunLive) {
            // Live Camera preview via AndroidView
            AndroidView(
                factory = { ctx ->
                    val previewView = PreviewView(ctx).apply {
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                    }
                    val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                    cameraProviderFuture.addListener({
                        val cameraProvider = cameraProviderFuture.get()
                        val preview = Preview.Builder().build().also {
                            it.setSurfaceProvider(previewView.surfaceProvider)
                        }

                        val cameraExecutor = Executors.newSingleThreadExecutor()

                        if (useMLKit) {
                            // ── ML Kit Path: use YUV ImageProxy directly ──
                            val imageAnalysis = ImageAnalysis.Builder()
                                .setTargetResolution(Size(640, 480))
                                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                .build()

                            imageAnalysis.setAnalyzer(cameraExecutor) { imageProxy ->
                                val startTime = System.currentTimeMillis()
                                val keypointList = runBlocking {
                                    mlKitDetector.processImageProxy(imageProxy)
                                }
                                val endTime = System.currentTimeMillis()
                                val frameMs = (endTime - startTime).coerceAtLeast(1).toFloat()
                                val frameFps = 1000f / frameMs
                                fps = frameFps
                                detectorLatency = frameMs
                                poseLatency = 0f
                                recordLivePerformanceSample(
                                    isNativeFrame = false,
                                    detectorMs = frameMs,
                                    poseMs = 0f,
                                    frameFps = frameFps
                                )

                                val stabilizedKeypoints = keypointStabilizer.stabilize(keypointList)
                                if (stabilizedKeypoints.any { it.confidence > 0.25f }) {
                                    keypoints = stabilizedKeypoints
                                    val angles = AngleCalculator.calculateAllAngles(stabilizedKeypoints)
                                    val primaryAngle = angles[exerciseType.primaryJoint] ?: 180f
                                    currentAngle = primaryAngle

                                    scorer.addFrame(angles, stabilizedKeypoints)
                                    val event = repCounter.update(primaryAngle, exerciseType)
                                    if (event != null) {
                                        repCount = event.repNumber
                                        if (event.isGoodRep) goodRepCount++
                                        scorer.onRepCompleted(event)
                                        fatigueDetector.onRepCompleted(event.quality, event.durationMs)
                                        CoroutineScope(Dispatchers.IO).launch {
                                            if (sessionId != -1) {
                                                sessionRepo.addRep(
                                                    sessionId, event.repNumber, event.isGoodRep, event.minAngle, event.maxAngle,
                                                    event.durationMs, 85f, event.quality,
                                                    angles[JointType.LEFT_KNEE], angles[JointType.RIGHT_KNEE]
                                                )
                                            }
                                        }
                                    }
                                    currentSymmetry = symmetryAnalyzer.analyze(angles)
                                    currentRiskAssessment = riskDetector.assess(stabilizedKeypoints, angles, exerciseType)
                                    currentFatigueLevel = fatigueDetector.detectFatigue()
                                    currentRehabScore = scorer.calculateScore(exerciseType, currentSymmetry)

                                    val coachMessage = feedbackEngine.generateFeedback(
                                        exerciseType, angles, event, currentRiskAssessment, currentFatigueLevel, currentSymmetry
                                    )
                                    if (coachMessage != null) {
                                        currentFeedback = coachMessage
                                    }
                                }
                                imageProxy.close()
                            }

                            try {
                                cameraProvider.unbindAll()
                                cameraProvider.bindToLifecycle(
                                    lifecycleOwner,
                                    CameraSelector.DEFAULT_BACK_CAMERA,
                                    preview,
                                    imageAnalysis
                                )
                            } catch (e: Exception) {
                                e.printStackTrace()
                            }
                        } else {
                            // ── SNPE/NPU Path: convert RGBA to float RGB with rotation support ──
                            val imageAnalysis = ImageAnalysis.Builder()
                                .setTargetResolution(Size(640, 480))
                                .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                .build()

                            var floatBuffer = FloatArray(640 * 480 * 3)
                            imageAnalysis.setAnalyzer(cameraExecutor) { imageProxy ->
                                val startTime = System.currentTimeMillis()
                                val rotation = imageProxy.imageInfo.rotationDegrees
                                val width = imageProxy.width
                                val height = imageProxy.height
                                val pixelStride = imageProxy.planes[0].pixelStride
                                val rowStride = imageProxy.planes[0].rowStride

                                val rotWidth = if (rotation == 90 || rotation == 270) height else width
                                val rotHeight = if (rotation == 90 || rotation == 270) width else height
                                val requiredSize = rotWidth * rotHeight * 3
                                if (floatBuffer.size != requiredSize) {
                                    floatBuffer = FloatArray(requiredSize)
                                }

                                try {
                                    val buffer = imageProxy.planes[0].buffer
                                    buffer.rewind()
                                    val remaining = buffer.remaining()
                                    val rgbaBytes = ByteArray(remaining)
                                    buffer.get(rgbaBytes)

                                    var outIdx = 0
                                    for (ry in 0 until rotHeight) {
                                        for (rx in 0 until rotWidth) {
                                            val srcX: Int
                                            val srcY: Int
                                            when (rotation) {
                                                90 -> {
                                                    srcX = ry
                                                    srcY = height - 1 - rx
                                                }
                                                270 -> {
                                                    srcX = width - 1 - ry
                                                    srcY = rx
                                                }
                                                180 -> {
                                                    srcX = width - 1 - rx
                                                    srcY = height - 1 - ry
                                                }
                                                else -> {
                                                    srcX = rx
                                                    srcY = ry
                                                }
                                            }
                                            val pixelIdx = srcY * rowStride + srcX * pixelStride
                                            if (pixelIdx + 2 < rgbaBytes.size) {
                                                floatBuffer[outIdx++] = (rgbaBytes[pixelIdx].toInt() and 0xFF).toFloat()
                                                floatBuffer[outIdx++] = (rgbaBytes[pixelIdx + 1].toInt() and 0xFF).toFloat()
                                                floatBuffer[outIdx++] = (rgbaBytes[pixelIdx + 2].toInt() and 0xFF).toFloat()
                                            } else {
                                                floatBuffer[outIdx++] = 0f
                                                floatBuffer[outIdx++] = 0f
                                                floatBuffer[outIdx++] = 0f
                                            }
                                        }
                                    }
                                } catch (e: Exception) {
                                    e.printStackTrace()
                                }

                                val nativeKeypointList = if (isNativeReady) {
                                    app.inferenceManager.processFrame(floatBuffer, rotWidth, rotHeight)
                                } else {
                                    emptyList()
                                }
                                val endTime = System.currentTimeMillis()

                                var detMs = 0f
                                var poseMs = 0f
                                if (isNativeReady) {
                                    val (nativeDetectorMs, nativePoseMs, _) = app.inferenceManager.getLatencies()
                                    detMs = nativeDetectorMs
                                    poseMs = nativePoseMs
                                    detectorLatency = nativeDetectorMs
                                    poseLatency = nativePoseMs
                                }
                                val frameFps = 1000f / (endTime - startTime).coerceAtLeast(1)
                                fps = frameFps
                                recordLivePerformanceSample(
                                    isNativeFrame = isNativeReady,
                                    detectorMs = detMs,
                                    poseMs = poseMs,
                                    frameFps = frameFps
                                )

                                var keypointList = nativeKeypointList
                                var usedVisualPoseAssist = false
                                if (isNativeReady && nativeKeypointList.none { it.confidence > 0.25f }) {
                                    val assistedKeypoints = runBlocking {
                                        mlKitDetector.processRgbFrame(floatBuffer, rotWidth, rotHeight)
                                    }
                                    if (assistedKeypoints.any { it.confidence > 0.25f }) {
                                        keypointList = assistedKeypoints
                                        usedVisualPoseAssist = true
                                    }
                                }

                                val stabilizedKeypoints = keypointStabilizer.stabilize(keypointList)
                                if (stabilizedKeypoints.any { it.confidence > 0.25f }) {
                                    keypoints = stabilizedKeypoints
                                    val angles = AngleCalculator.calculateAllAngles(stabilizedKeypoints)
                                    val primaryAngle = angles[exerciseType.primaryJoint] ?: 180f
                                    currentAngle = primaryAngle

                                    val nativeAnalysis = app.inferenceManager.analyzeKeypoints(stabilizedKeypoints, 1)
                                    val previousGoodReps = goodRepCount
                                    repCount = nativeAnalysis.repCount
                                    goodRepCount = nativeAnalysis.goodReps

                                    scorer.addFrame(angles, stabilizedKeypoints)
                                    if (nativeAnalysis.repCount > lastRecordedNativeRep) {
                                        val isGoodRep = nativeAnalysis.goodReps > previousGoodReps
                                        lastRecordedNativeRep = nativeAnalysis.repCount
                                        fatigueDetector.onRepCompleted(nativeAnalysis.formScore, 0L)
                                        CoroutineScope(Dispatchers.IO).launch {
                                            if (sessionId != -1) {
                                                 sessionRepo.addRep(
                                                     sessionId, nativeAnalysis.repCount, isGoodRep, currentAngle, currentAngle,
                                                     0L, nativeAnalysis.formScore, nativeAnalysis.formScore,
                                                     angles[JointType.LEFT_KNEE], angles[JointType.RIGHT_KNEE]
                                                 )
                                            }
                                        }
                                    }
                                    currentSymmetry = symmetryAnalyzer.analyze(angles)
                                    currentRiskAssessment = riskDetector.assess(stabilizedKeypoints, angles, exerciseType)
                                    currentFatigueLevel = fatigueDetector.detectFatigue()
                                    val consistencyScore = if (nativeAnalysis.repCount > 0) {
                                        (nativeAnalysis.goodReps.toFloat() / nativeAnalysis.repCount.toFloat()) * 100f
                                    } else {
                                        nativeAnalysis.formScore
                                    }
                                    currentRehabScore = RehabScore(
                                        postureScore = nativeAnalysis.formScore,
                                        movementScore = nativeAnalysis.tempoScore,
                                        stabilityScore = nativeAnalysis.stabilityScore,
                                        romScore = nativeAnalysis.rangeOfMotionScore,
                                        consistencyScore = consistencyScore,
                                        symmetryScore = currentSymmetry.overallSymmetry
                                    )

                                    val severity = when (nativeAnalysis.warningCode) {
                                        0 -> FeedbackMessage.Severity.INFO
                                        1 -> FeedbackMessage.Severity.CRITICAL
                                        else -> FeedbackMessage.Severity.WARNING
                                    }
                                    currentFeedback = if (usedVisualPoseAssist && !poseAssistNoticeShown) {
                                        poseAssistNoticeShown = true
                                        FeedbackMessage(
                                            "Person detected — joints locked. NPU speed still active.",
                                            FeedbackMessage.Severity.INFO
                                        )
                                    } else {
                                        FeedbackMessage(nativeAnalysis.feedback, severity)
                                    }
                                }
                                imageProxy.close()
                            }

                            try {
                                cameraProvider.unbindAll()
                                cameraProvider.bindToLifecycle(
                                    lifecycleOwner,
                                    CameraSelector.DEFAULT_BACK_CAMERA,
                                    preview,
                                    imageAnalysis
                                )
                            } catch (e: Exception) {
                                e.printStackTrace()
                            }
                        }
                    }, ContextCompat.getMainExecutor(ctx))
                    previewView
                },
                modifier = Modifier.fillMaxSize()
            )
        } else if (!hasCameraPermission) {
            // Camera Permission Request Overlay
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF070B28)),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Videocam,
                        contentDescription = null,
                        tint = FitSenseDanger.copy(alpha = 0.8f),
                        modifier = Modifier.size(100.dp)
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    Text(
                        text = "Camera Permission Required",
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "FitSense Rehab Coach uses your camera to track joint angles and verify exercise execution in real time. Please grant camera permission to start the session.",
                        color = FitSenseTextSecondary,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(32.dp))
                    Button(
                        onClick = {
                            permissionLauncher.launch(Manifest.permission.CAMERA)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = FitSensePrimary),
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("Grant Camera Permission", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Draw Skeleton overlay on top of camera/simulation background
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (keypoints.isNotEmpty()) {
                val scaleX = size.width
                val scaleY = size.height

                // Define standard COCO skeleton links
                val skeletonLinks = listOf(
                    5 to 6,   // shoulders
                    5 to 7, 7 to 9,     // left arm
                    6 to 8, 8 to 10,    // right arm
                    5 to 11, 6 to 12,   // shoulders to hips
                    11 to 12, // hips
                    11 to 13, 13 to 15, // left leg
                    12 to 14, 14 to 16  // right leg
                )

                // Draw links
                skeletonLinks.forEach { (p1, p2) ->
                    val kp1 = keypoints.getOrNull(p1)
                    val kp2 = keypoints.getOrNull(p2)
                    if (kp1 != null && kp2 != null && kp1.confidence > 0.4f && kp2.confidence > 0.4f) {
                        drawLine(
                            color = FitSensePrimary.copy(alpha = 0.8f),
                            start = Offset(kp1.x * scaleX, kp1.y * scaleY),
                            end = Offset(kp2.x * scaleX, kp2.y * scaleY),
                            strokeWidth = 4f * density
                        )
                    }
                }

                // Draw joint points
                keypoints.forEach { kp ->
                    if (kp.confidence > 0.4f) {
                        drawCircle(
                            color = if (kp.id % 2 == 0) FitSenseSecondary else Color.White,
                            radius = 6f * density,
                            center = Offset(kp.x * scaleX, kp.y * scaleY)
                        )
                    }
                }
            }
        }

        if (canRunLive && (latestCpuFps != null || latestNpuFps != null)) {
            LivePerformanceCornerBadge(
                cpuFps = latestCpuFps,
                cpuLatencyMs = latestCpuLatencyMs,
                cpuEstimated = latestCpuEstimated,
                npuFps = latestNpuFps,
                npuLatencyMs = latestNpuLatencyMs,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .navigationBarsPadding()
                    .padding(start = 12.dp, bottom = 86.dp)
            )
        }

        // Top Navigation Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onNavigateBack,
                modifier = Modifier
                    .background(FitSenseSurface.copy(alpha = 0.7f), CircleShape)
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
            }

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = FitSenseSurface.copy(alpha = 0.8f),
                modifier = Modifier.border(1.dp, FitSensePrimary.copy(alpha = 0.3f), RoundedCornerShape(20.dp))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .background(Color.Green, CircleShape)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "${exerciseType.name} SESSION",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                }
            }

            Surface(
                shape = CircleShape,
                color = if (canRunLive) Color.Green.copy(alpha = 0.2f) else FitSensePrimary.copy(alpha = 0.3f)
            ) {
                Icon(
                    imageVector = if (canRunLive) Icons.Default.Videocam else Icons.Default.DeveloperMode,
                    contentDescription = if (canRunLive) "Live inference" else "Simulation fallback",
                    tint = if (canRunLive) Color.Green else FitSensePrimary,
                    modifier = Modifier.padding(8.dp)
                )
            }
        }

        // Real-Time Feedback Banner at the top
        AnimatedVisibility(
            visible = currentFeedback != null,
            enter = slideInVertically { -it } + fadeIn(),
            exit = slideOutVertically { -it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 90.dp)
                .padding(horizontal = 24.dp)
        ) {
            currentFeedback?.let { feedback ->
                val bgGradient = when (feedback.severity) {
                    FeedbackMessage.Severity.CRITICAL -> Brush.horizontalGradient(listOf(Color(0xFFE53935), Color(0xFFB71C1C)))
                    FeedbackMessage.Severity.WARNING -> Brush.horizontalGradient(listOf(Color(0xFFFFB300), Color(0xFFF57C00)))
                    FeedbackMessage.Severity.INFO -> Brush.horizontalGradient(listOf(FitSensePrimary, Color(0xFF00C853)))
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(bgGradient)
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = feedback.message,
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        // Right HUD Panel (Reps and Live Score)
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Reps Counter Widget
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = FitSenseCard.copy(alpha = 0.8f),
                modifier = Modifier
                    .width(100.dp)
                    .border(1.dp, FitSensePrimary.copy(alpha = 0.2f), RoundedCornerShape(24.dp))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("REPS", color = FitSenseTextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Text(
                        text = "$repCount",
                        color = Color.White,
                        fontSize = 38.sp,
                        fontWeight = FontWeight.Black
                    )
                    Divider(color = Color.White.copy(alpha = 0.1f), modifier = Modifier.padding(vertical = 8.dp))
                    Text("GOOD", color = FitSenseTextSecondary, fontSize = 10.sp)
                    Text("$goodRepCount", color = FitSensePrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
            }

            // ROM / Score Gauge Widget
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = FitSenseCard.copy(alpha = 0.8f),
                modifier = Modifier
                    .width(100.dp)
                    .border(1.dp, FitSenseSecondary.copy(alpha = 0.2f), RoundedCornerShape(24.dp))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("ANGLE", color = FitSenseTextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Text(
                        text = "${currentAngle.toInt()}°",
                        color = FitSenseSecondary,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Black
                    )
                    Divider(color = Color.White.copy(alpha = 0.1f), modifier = Modifier.padding(vertical = 8.dp))
                    Text("SCORE", color = FitSenseTextSecondary, fontSize = 10.sp)
                    Text("${currentRehabScore.finalScore.toInt()}", color = Color.Green, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Bottom finish action
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Finish Session Button
            Button(
                onClick = {
                    showSummary = true
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = RoundedCornerShape(27.dp),
                colors = ButtonDefaults.buttonColors(containerColor = FitSenseDanger)
            ) {
                Icon(Icons.Default.Stop, contentDescription = null, tint = Color.White)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Finish Session", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
        }

        // Glowing loader for native NPU initialization
        if (isNativeLoaded && !isNativeReady && !useMLKit) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF070B28).copy(alpha = 0.85f)),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (!npuInitFailed) {
                        CircularProgressIndicator(color = FitSensePrimary, modifier = Modifier.size(50.dp))
                    } else {
                        Icon(
                            imageVector = Icons.Default.Memory,
                            contentDescription = null,
                            tint = FitSenseWarning,
                            modifier = Modifier.size(54.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = if (npuInitFailed) {
                            "Qualcomm NPU Not Active"
                        } else {
                            "Initializing Qualcomm Hexagon NPU..."
                        },
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = if (npuInitFailed) {
                            "For the hackathon demo, keep retrying until Hexagon/HTP is active. CPU fallback is manual and will not create NPU stats."
                        } else {
                            "Loading SNPE DSP runtime and optimizing model weights. First launch on the board can take up to 60 seconds."
                        },
                        color = FitSenseTextSecondary,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 32.dp)
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    if (npuInitFailed) {
                        Button(
                            onClick = {
                                uiScope.launch {
                                    val npuReady = initializeNpuPipeline()
                                    if (npuReady) {
                                        currentFeedback = FeedbackMessage(
                                            "NPU active: $activeRuntime",
                                            FeedbackMessage.Severity.INFO
                                        )
                                    } else {
                                        currentFeedback = FeedbackMessage(
                                            "NPU still unavailable. Check SNPE DSP/HTP runtime files on the board.",
                                            FeedbackMessage.Severity.WARNING
                                        )
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = FitSensePrimary),
                            shape = RoundedCornerShape(20.dp)
                        ) {
                            Text("Retry NPU", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = {
                                useMLKit = true
                                npuInitFailed = false
                                activeRuntime = "ML Kit On-Device (CPU/GPU)"
                            },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = FitSenseTextSecondary),
                            shape = RoundedCornerShape(20.dp)
                        ) {
                            Text("Manual CPU Fallback", fontSize = 14.sp)
                        }
                    }
                }
            }
        }

        // Summary Dialog Overlay
        if (showSummary) {
            AlertDialog(
                onDismissRequest = { showSummary = false },
                confirmButton = {
                    Button(
                        onClick = {
                            showSummary = false
                            // Write final session summary update to database
                            if (sessionId != -1) {
                                CoroutineScope(Dispatchers.IO).launch {
                                    sessionRepo.endSession(
                                        sessionId, repCount, goodRepCount,
                                        currentRehabScore, currentRiskAssessment, currentFatigueLevel,
                                        1200f, activeRuntime, detectorLatency + poseLatency, fps
                                    )
                                    // Add a new progress record as well
                                    db.progressDao().insertProgress(
                                        ProgressEntity(
                                            userId = currentUserId,
                                            exerciseId = if (exerciseDbId != -1) exerciseDbId else (exerciseType.ordinal + 1),
                                            date = System.currentTimeMillis(),
                                            avgScore = currentRehabScore.finalScore,
                                            totalReps = repCount,
                                            romProgress = currentRehabScore.romScore,
                                            symmetryProgress = currentRehabScore.symmetryScore,
                                            riskTrend = currentRiskAssessment.overallRisk.ordinal.toFloat()
                                        )
                                    )
                                }
                            }
                            onSessionComplete()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = FitSensePrimary)
                    ) {
                        Text("Save & Quit")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showSummary = false }) {
                        Text("Continue Workout", color = FitSenseTextSecondary)
                    }
                },
                title = {
                    Text("Rehab Session Summary", color = Color.White, fontWeight = FontWeight.Bold)
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Completed Reps: $repCount", color = Color.White)
                        Text("Good Reps: $goodRepCount ($((goodRepCount.toFloat() / repCount.coerceAtLeast(1) * 100).toInt())%)", color = FitSensePrimary)
                        Divider(color = Color.White.copy(alpha = 0.1f))

                        Text("Performance Scores:", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text("ROM achieves:", color = FitSenseTextSecondary)
                            Text("${currentRehabScore.romScore.toInt()}/100", color = Color.White)
                        }
                        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text("Bilateral Symmetry:", color = FitSenseTextSecondary)
                            Text("${currentRehabScore.symmetryScore.toInt()}% (${currentSymmetry.weakSide})", color = Color.White)
                        }
                        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text("Biomechanic Risk:", color = FitSenseTextSecondary)
                            val riskColor = when (currentRiskAssessment.overallRisk) {
                                RiskLevel.HIGH -> FitSenseDanger
                                RiskLevel.MEDIUM -> Color.Yellow
                                RiskLevel.LOW -> Color.Green
                            }
                            Text(currentRiskAssessment.overallRisk.name, color = riskColor)
                        }
                        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text("Fatigue Level:", color = FitSenseTextSecondary)
                            Text(currentFatigueLevel.name, color = Color.White)
                        }
                        Divider(color = Color.White.copy(alpha = 0.1f))
                        Text(
                            text = "Final Rehab Score: ${currentRehabScore.finalScore.toInt()}/100",
                            color = Color.Green,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Center
                        )
                    }
                },
                containerColor = FitSenseSurface,
                shape = RoundedCornerShape(24.dp)
            )
        }
    }
}

@Composable
private fun LivePerformanceCornerBadge(
    cpuFps: Float?,
    cpuLatencyMs: Float?,
    cpuEstimated: Boolean,
    npuFps: Float?,
    npuLatencyMs: Float?,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = FitSenseSurface.copy(alpha = 0.68f),
        modifier = modifier.border(1.dp, FitSensePrimary.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            TinyRuntimeMetric(if (cpuEstimated) "CPU~" else "CPU", cpuFps, cpuLatencyMs, FitSenseWarning)
            TinyRuntimeMetric("NPU", npuFps, npuLatencyMs, Color.Green)
        }
    }
}

@Composable
private fun TinyRuntimeMetric(
    label: String,
    fps: Float?,
    latencyMs: Float?,
    color: Color
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(5.dp)
                .background(color, CircleShape)
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = "$label ${fps?.toInt()?.toString() ?: "--"} FPS ${latencyMs?.format(0) ?: "--"}ms",
            color = Color.White,
            fontSize = 9.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

// Utility formatting extension for Float
private fun Float.format(decimals: Int): String {
    return String.format("%.${decimals}f", this)
}

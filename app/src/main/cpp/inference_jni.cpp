/**
 * @file inference_jni.cpp
 * @brief JNI bridge connecting Android (Kotlin) to native SNPE inference
 * 
 * This is the main entry point for all native AI inference in FitSense.
 * It manages the full pipeline: preprocessing → detection → pose → keypoints.
 * 
 * JNI Package: com.fitsense.rehabcoach.inference.InferenceManager
 */

#include <jni.h>
#include <android/log.h>
#include <string>
#include <vector>
#include <chrono>
#include <mutex>
#include <array>
#include <sstream>
#include <algorithm>
#include <cstdlib>

#include "SNPE/SNPEFactory.hpp"
#include "DlSystem/DlVersion.hpp"
#include "snpe_inference.h"
#include "person_detector.h"
#include "pose_estimator.h"
#include "frame_preprocessor.h"
#include "benchmark.h"
#include "exercise_analyzer.h"

#define LOG_TAG "FitSenseNPU"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

// ============================================================================
// Global instances
// ============================================================================
static fitsense::SNPEInference g_detector;
static fitsense::SNPEInference g_poseModel;
static fitsense::PersonDetector g_personDetector;
static fitsense::PoseEstimator g_poseEstimator;
static fitsense::FramePreprocessor g_preprocessor;
static fitsense::ExerciseAnalyzer g_exerciseAnalyzer;
static std::mutex g_inferenceMutex;
static std::string g_detectorModelPath;
static std::string g_poseModelPath;

// Latency tracking
static float g_detectorLatency = 0.0f;
static float g_poseLatency = 0.0f;
static float g_totalLatency = 0.0f;

// ============================================================================
// Helper: Convert JNI string to std::string
// ============================================================================
static std::string jstringToString(JNIEnv* env, jstring jstr) {
    if (!jstr) return "";
    const char* chars = env->GetStringUTFChars(jstr, nullptr);
    std::string result(chars);
    env->ReleaseStringUTFChars(jstr, chars);
    return result;
}

// ============================================================================
// Helper: Map runtime string to enum
// ============================================================================
static fitsense::Runtime parseRuntime(const std::string& rt) {
    if (rt == "NPU" || rt == "DSP" || rt == "HTP" || rt == "D") return fitsense::Runtime::NPU;
    if (rt == "GPU" || rt == "G") return fitsense::Runtime::GPU;
    return fitsense::Runtime::CPU;
}

static std::string buildAdspLibraryPath(const std::string& nativeLibPath) {
    return nativeLibPath +
        ";/data/local/tmp/mv_dlc"
        ";/vendor/lib64/rfsa/adsp"
        ";/vendor/lib/rfsa/adsp"
        ";/system/vendor/lib64/rfsa/adsp"
        ";/vendor/dsp/cdsp"
        ";/system/lib/rfsa/adsp"
        ";/system/vendor/lib/rfsa/adsp"
        ";/dsp";
}

static bool setAdspLibraryPath(const std::string& nativeLibPath) {
    std::string adspPath = buildAdspLibraryPath(nativeLibPath);

    LOGI("ADSP_LIBRARY_PATH = %s", adspPath.c_str());
    return setenv("ADSP_LIBRARY_PATH", adspPath.c_str(), 1) == 0;
}

static std::string sanitizeField(std::string value) {
    for (char& ch : value) {
        if (ch == '\t' || ch == '\n' || ch == '\r') {
            ch = ' ';
        }
    }
    return value;
}

static std::string serializeAnalyzerResult(const fitsense::AnalyzerResult& result) {
    std::ostringstream out;
    out << result.exerciseId << '\t'
        << result.stageId << '\t'
        << result.repCount << '\t'
        << result.goodReps << '\t'
        << result.badReps << '\t'
        << result.formScore << '\t'
        << result.rangeOfMotionScore << '\t'
        << result.stabilityScore << '\t'
        << result.tempoScore << '\t'
        << result.warningCode << '\t'
        << result.personCount << '\t'
        << result.goalMode << '\t'
        << sanitizeField(result.exerciseName) << '\t'
        << sanitizeField(result.stageName) << '\t'
        << sanitizeField(result.feedback);
    return out.str();
}

// ============================================================================
// JNI EXPORTS
// ============================================================================
extern "C" {

JNIEXPORT jboolean JNICALL
Java_com_fitsense_rehabcoach_inference_InferenceManager_nativeSetAdspLibraryPath(
    JNIEnv* env, jobject /* thiz */, jstring nativeLibPath) {
    std::string path = jstringToString(env, nativeLibPath);
    return setAdspLibraryPath(path) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jstring JNICALL
Java_com_fitsense_rehabcoach_inference_InferenceManager_nativeGetRuntimeDiagnostics(
    JNIEnv* env, jobject /* thiz */, jstring nativeLibPath) {
    std::string path = jstringToString(env, nativeLibPath);
    bool adspSet = setAdspLibraryPath(path);

    auto version = zdl::SNPE::SNPEFactory::getLibraryVersion();
    bool unsignedDsp = zdl::SNPE::SNPEFactory::isRuntimeAvailable(
        zdl::DlSystem::Runtime_t::DSP,
        zdl::DlSystem::RuntimeCheckOption_t::UNSIGNEDPD_CHECK
    );
    bool signedDsp = zdl::SNPE::SNPEFactory::isRuntimeAvailable(zdl::DlSystem::Runtime_t::DSP);
    bool gpu = zdl::SNPE::SNPEFactory::isRuntimeAvailable(zdl::DlSystem::Runtime_t::GPU);
    bool cpu = zdl::SNPE::SNPEFactory::isRuntimeAvailable(zdl::DlSystem::Runtime_t::CPU);

    std::ostringstream out;
    out << "SNPE=" << version.asString().c_str()
        << "\nADSP_PATH_SET=" << (adspSet ? "true" : "false")
        << "\nADSP_LIBRARY_PATH=" << buildAdspLibraryPath(path)
        << "\nUNSIGNED_DSP=" << (unsignedDsp ? "present" : "absent")
        << "\nSIGNED_DSP=" << (signedDsp ? "present" : "absent")
        << "\nGPU=" << (gpu ? "present" : "absent")
        << "\nCPU=" << (cpu ? "present" : "absent");

    std::string report = out.str();
    LOGI("Runtime diagnostics:\n%s", report.c_str());
    return env->NewStringUTF(report.c_str());
}

/**
 * Initialize both models (person detector + pose estimator).
 * Called once at app startup.
 */
JNIEXPORT jboolean JNICALL
Java_com_fitsense_rehabcoach_inference_InferenceManager_nativeInitModels(
    JNIEnv* env, jobject /* thiz */,
    jstring detectorPath, jstring posePath, jstring runtime) {
    
    std::lock_guard<std::mutex> lock(g_inferenceMutex);
    
    std::string detPath = jstringToString(env, detectorPath);
    std::string posPath = jstringToString(env, posePath);
    std::string rtStr = jstringToString(env, runtime);
    
    auto rt = parseRuntime(rtStr);
    g_detectorModelPath = detPath;
    g_poseModelPath = posPath;
    
    LOGI("=== FitSense NPU Initialization ===");
    LOGI("Detector model: %s", detPath.c_str());
    LOGI("Pose model: %s", posPath.c_str());
    LOGI("Requested runtime: %s", rtStr.c_str());
    
    // Initialize person detector (YoloNAS)
    bool detOk = g_detector.initialize(detPath, rt);
    if (!detOk) {
        LOGE("Failed to initialize person detector");
        return JNI_FALSE;
    }
    LOGI("Person detector initialized on %s", g_detector.getRuntimeName().c_str());
    
    // Initialize pose estimator (HRNet)
    bool poseOk = g_poseModel.initialize(posPath, rt);
    if (!poseOk) {
        LOGE("Failed to initialize pose estimator");
        return JNI_FALSE;
    }
    LOGI("Pose estimator initialized on %s", g_poseModel.getRuntimeName().c_str());
    
    LOGI("=== FitSense NPU Ready ===");
    return JNI_TRUE;
}

/**
 * Process a single camera frame through the full pipeline:
 * Frame → Person Detection → Crop → Pose Estimation → Keypoints
 * 
 * @param rgbData Flat array of RGB pixel values [H*W*3], range [0, 255]
 * @param width Frame width
 * @param height Frame height
 * @return Flat array of keypoints: [x0,y0,c0, x1,y1,c1, ..., x16,y16,c16] = 51 floats
 *         Coordinates are normalized [0,1]. Returns empty array if no person detected.
 */
JNIEXPORT jfloatArray JNICALL
Java_com_fitsense_rehabcoach_inference_InferenceManager_nativeProcessFrame(
    JNIEnv* env, jobject /* thiz */,
    jfloatArray rgbData, jint width, jint height) {
    
    std::lock_guard<std::mutex> lock(g_inferenceMutex);
    auto totalStart = std::chrono::high_resolution_clock::now();
    
    // Get input data
    jfloat* data = env->GetFloatArrayElements(rgbData, nullptr);
    jsize dataLen = env->GetArrayLength(rgbData);
    
    if (!data || dataLen < width * height * 3) {
        LOGE("Invalid input data: len=%d, expected=%d", dataLen, width * height * 3);
        if (data) env->ReleaseFloatArrayElements(rgbData, data, 0);
        return env->NewFloatArray(0);
    }
    
    // ── STAGE 1: Person Detection (YoloNAS) ──
    auto detInput = g_preprocessor.preprocessForDetection(data, width, height);
    auto detResult = g_detector.execute(detInput, {1, 3, 640, 640});
    g_detectorLatency = detResult.latencyMs;
    
    if (!detResult.success || detResult.output.empty()) {
        env->ReleaseFloatArrayElements(rgbData, data, 0);
        return env->NewFloatArray(0);
    }
    
    // Post-process detections
    auto detections = g_personDetector.processDetections(
        detResult.output, width, height);
    auto bestPerson = g_personDetector.getBestPerson(detections);
    
    if (bestPerson.classId < 0 || bestPerson.confidence < 0.3f) {
        // No person detected
        env->ReleaseFloatArrayElements(rgbData, data, 0);
        return env->NewFloatArray(0);
    }
    
    // ── STAGE 2: Pose Estimation (HRNet) ──
    auto poseInput = g_preprocessor.preprocessForPose(
        data, width, height,
        bestPerson.x1, bestPerson.y1, bestPerson.x2, bestPerson.y2);
    
    auto poseResult = g_poseModel.execute(poseInput, {1, 3, 384, 288});
    g_poseLatency = poseResult.latencyMs;
    
    env->ReleaseFloatArrayElements(rgbData, data, 0);
    
    if (!poseResult.success || poseResult.output.empty()) {
        return env->NewFloatArray(0);
    }
    
    // Post-process heatmaps to keypoints
    // We must calculate the exact same expanded bounding box crop coordinates used in frame_preprocessor.cpp
    int cropX = static_cast<int>(bestPerson.x1 * width);
    int cropY = static_cast<int>(bestPerson.y1 * height);
    int cropW = static_cast<int>((bestPerson.x2 - bestPerson.x1) * width);
    int cropH = static_cast<int>((bestPerson.y2 - bestPerson.y1) * height);
    
    int expandX = static_cast<int>(cropW * 0.1f);
    int expandY = static_cast<int>(cropH * 0.1f);
    cropX = std::max(0, cropX - expandX);
    cropY = std::max(0, cropY - expandY);
    cropW = std::min(width - cropX, cropW + 2 * expandX);
    cropH = std::min(height - cropY, cropH + 2 * expandY);
    
    cropW = std::max(1, cropW);
    cropH = std::max(1, cropH);
    
    float normCropX = static_cast<float>(cropX) / width;
    float normCropY = static_cast<float>(cropY) / height;
    float normCropW = static_cast<float>(cropW) / width;
    float normCropH = static_cast<float>(cropH) / height;
    
    auto keypoints = g_poseEstimator.processSimCC(
        poseResult.output,
        normCropX, normCropY, normCropW, normCropH,
        width, height);
    
    // ── PACK RESULTS ──
    // Format: [x0,y0,c0, x1,y1,c1, ..., x16,y16,c16] = 51 floats
    const int numFloats = 17 * 3;
    std::vector<float> outputData(numFloats);
    for (int i = 0; i < 17; i++) {
        outputData[i * 3 + 0] = keypoints[i].x;
        outputData[i * 3 + 1] = keypoints[i].y;
        outputData[i * 3 + 2] = keypoints[i].confidence;
    }
    
    auto totalEnd = std::chrono::high_resolution_clock::now();
    g_totalLatency = std::chrono::duration<float, std::milli>(
        totalEnd - totalStart).count();
    
    jfloatArray result = env->NewFloatArray(numFloats);
    env->SetFloatArrayRegion(result, 0, numFloats, outputData.data());
    return result;
}

/**
 * Analyze COCO keypoints with the FitSense exercise analyzer from the ZIP model.
 * @return Tab-separated AnalyzerResult fields parsed by Kotlin.
 */
JNIEXPORT jstring JNICALL
Java_com_fitsense_rehabcoach_inference_InferenceManager_nativeAnalyzeKeypoints(
    JNIEnv* env, jobject /* thiz */,
    jfloatArray keypointData, jint personCount) {

    std::lock_guard<std::mutex> lock(g_inferenceMutex);

    std::array<fitsense::Keypoint, fitsense::kNumKeypoints> keypoints{};
    jsize dataLen = env->GetArrayLength(keypointData);
    jfloat* data = env->GetFloatArrayElements(keypointData, nullptr);

    if (data && dataLen >= fitsense::kNumKeypoints * 3) {
        for (int i = 0; i < fitsense::kNumKeypoints; ++i) {
            const int offset = i * 3;
            keypoints[i] = {
                data[offset],
                data[offset + 1],
                data[offset + 2]
            };
        }
    }

    if (data) {
        env->ReleaseFloatArrayElements(keypointData, data, JNI_ABORT);
    }

    fitsense::AnalyzerResult analysis = g_exerciseAnalyzer.analyze(keypoints, personCount);
    std::string serialized = serializeAnalyzerResult(analysis);
    return env->NewStringUTF(serialized.c_str());
}

JNIEXPORT void JNICALL
Java_com_fitsense_rehabcoach_inference_InferenceManager_nativeResetAnalyzer(
    JNIEnv* /* env */, jobject /* thiz */) {

    std::lock_guard<std::mutex> lock(g_inferenceMutex);
    g_exerciseAnalyzer.resetSession();
}

JNIEXPORT void JNICALL
Java_com_fitsense_rehabcoach_inference_InferenceManager_nativeSetAnalyzerGoalMode(
    JNIEnv* /* env */, jobject /* thiz */, jint goalMode) {

    std::lock_guard<std::mutex> lock(g_inferenceMutex);
    g_exerciseAnalyzer.setGoalMode(goalMode);
}

JNIEXPORT void JNICALL
Java_com_fitsense_rehabcoach_inference_InferenceManager_nativeSetAnalyzerExerciseMode(
    JNIEnv* /* env */, jobject /* thiz */, jint exerciseId) {

    std::lock_guard<std::mutex> lock(g_inferenceMutex);
    g_exerciseAnalyzer.setExerciseMode(exerciseId);
}

/**
 * Get latencies from the last frame processing.
 * @return [detectorLatencyMs, poseLatencyMs, totalLatencyMs]
 */
JNIEXPORT jfloatArray JNICALL
Java_com_fitsense_rehabcoach_inference_InferenceManager_nativeGetLatencies(
    JNIEnv* env, jobject /* thiz */) {
    
    float latencies[3] = { g_detectorLatency, g_poseLatency, g_totalLatency };
    jfloatArray result = env->NewFloatArray(3);
    env->SetFloatArrayRegion(result, 0, 3, latencies);
    return result;
}

/**
 * Run a full benchmark suite on a specific runtime.
 * @return [avgLatMs, fps, minLatMs, maxLatMs, p95LatMs] × 2 (detector + pose) = 10 floats
 */
JNIEXPORT jfloatArray JNICALL
Java_com_fitsense_rehabcoach_inference_InferenceManager_nativeRunBenchmark(
    JNIEnv* env, jobject /* thiz */,
    jstring runtime, jint iterations) {
    
    std::lock_guard<std::mutex> lock(g_inferenceMutex);
    std::string rtStr = jstringToString(env, runtime);
    int measuredIterations = std::max(1, static_cast<int>(iterations));
    int warmupIterations = std::min(3, std::max(1, measuredIterations / 2));
    
    LOGI("Running benchmark on %s, %d iterations", rtStr.c_str(), measuredIterations);
    
    // Create dummy inputs
    std::vector<float> detInput(3 * 640 * 640, 0.5f);
    std::vector<float> poseInput(3 * 384 * 288, 0.5f);

    fitsense::SNPEInference benchmarkDetector;
    fitsense::SNPEInference benchmarkPose;
    fitsense::SNPEInference* detectorModel = &g_detector;
    fitsense::SNPEInference* poseModel = &g_poseModel;

    if (!g_detectorModelPath.empty() && !g_poseModelPath.empty()) {
        auto rt = parseRuntime(rtStr);
        bool detectorReady = benchmarkDetector.initialize(g_detectorModelPath, rt);
        bool poseReady = benchmarkPose.initialize(g_poseModelPath, rt);
        if (detectorReady && poseReady) {
            detectorModel = &benchmarkDetector;
            poseModel = &benchmarkPose;
        } else {
            LOGE("Benchmark model initialization failed for %s", rtStr.c_str());
            float emptyResults[10] = {0};
            jfloatArray empty = env->NewFloatArray(10);
            env->SetFloatArrayRegion(empty, 0, 10, emptyResults);
            return empty;
        }
    }
    
    auto detBench = fitsense::Benchmark::run(
        *detectorModel, detInput, {1, 3, 640, 640}, warmupIterations, measuredIterations);
    auto poseBench = fitsense::Benchmark::run(
        *poseModel, poseInput, {1, 3, 384, 288}, warmupIterations, measuredIterations);
    
    float results[10] = {
        detBench.avgLatencyMs, detBench.fps,
        detBench.minLatencyMs, detBench.maxLatencyMs, detBench.p95LatencyMs,
        poseBench.avgLatencyMs, poseBench.fps,
        poseBench.minLatencyMs, poseBench.maxLatencyMs, poseBench.p95LatencyMs
    };
    
    jfloatArray result = env->NewFloatArray(10);
    env->SetFloatArrayRegion(result, 0, 10, results);
    return result;
}

/**
 * Get the name of the active runtime.
 */
JNIEXPORT jstring JNICALL
Java_com_fitsense_rehabcoach_inference_InferenceManager_nativeGetRuntimeName(
    JNIEnv* env, jobject /* thiz */) {
    
    std::string name = g_detector.getRuntimeName();
    return env->NewStringUTF(name.c_str());
}

/**
 * Release all native resources.
 */
JNIEXPORT void JNICALL
Java_com_fitsense_rehabcoach_inference_InferenceManager_nativeRelease(
    JNIEnv* /* env */, jobject /* thiz */) {
    
    std::lock_guard<std::mutex> lock(g_inferenceMutex);
    g_detector.release();
    g_poseModel.release();
    LOGI("All native resources released");
}

} // extern "C"

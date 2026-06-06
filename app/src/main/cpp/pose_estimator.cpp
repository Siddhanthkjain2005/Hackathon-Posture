/**
 * @file pose_estimator.cpp
 * @brief DWPose (SimCC) pose estimation post-processing implementation
 * 
 * Converts SimCC coordinate classification output into 17 COCO keypoint
 * coordinates mapped back to original image space.
 *
 * SimCC represents each keypoint coordinate as a 1D classification problem:
 *   - simcc_x[k][i] = probability that keypoint k has x-coordinate i/2
 *   - simcc_y[k][j] = probability that keypoint k has y-coordinate j/2
 * The argmax of each row gives the coordinate, and the max value is confidence.
 */

#include "pose_estimator.h"
#include <android/log.h>
#include <algorithm>
#include <cmath>
#include <numeric>

#define LOG_TAG "FitSenseNPU"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, LOG_TAG, __VA_ARGS__)

namespace fitsense {

void PoseEstimator::findArgmax(const float* data, int size, int& idx, float& confidence) {
    idx = 0;
    float maxVal = data[0];
    float sumVal = data[0];
    
    for (int i = 1; i < size; i++) {
        sumVal += data[i];
        if (data[i] > maxVal) {
            maxVal = data[i];
            idx = i;
        }
    }
    
    // Check if the data is already softmaxed/normalized (sums to ~1.0)
    if (sumVal >= 0.8f && sumVal <= 1.2f) {
        // If it's already normalized, confidence is the sum of a small window around the peak
        float windowSum = 0.0f;
        for (int i = std::max(0, idx - 5); i <= std::min(size - 1, idx + 5); i++) {
            windowSum += data[i];
        }
        confidence = std::min(1.0f, windowSum);
    } else {
        // If they are raw logits, apply softmax over the array
        float sumExp = 0.0f;
        for (int i = 0; i < size; i++) {
            sumExp += std::exp(data[i] - maxVal);
        }
        // Confidence is the softmax probability of a small window around the peak
        float windowExpSum = 0.0f;
        for (int i = std::max(0, idx - 5); i <= std::min(size - 1, idx + 5); i++) {
            windowExpSum += std::exp(data[i] - maxVal);
        }
        confidence = windowExpSum / sumExp;
    }
}

std::vector<Keypoint2D> PoseEstimator::processSimCC(
    const std::vector<float>& rawOutput,
    float bboxX, float bboxY, float bboxW, float bboxH,
    int origWidth, int origHeight) {
    
    std::vector<Keypoint2D> keypoints(NUM_KP);
    
    // Expected output size: TOTAL_KP × SIMCC_X_BINS + TOTAL_KP × SIMCC_Y_BINS
    const int simccXSize = TOTAL_KP * SIMCC_X_BINS;  // 133 × 576 = 76608
    const int simccYSize = TOTAL_KP * SIMCC_Y_BINS;  // 133 × 768 = 102144
    const int expectedSize = simccXSize + simccYSize; // 178752
    
    if (static_cast<int>(rawOutput.size()) < expectedSize) {
        LOGW("DWPose output size %zu, expected %d. Output may be truncated.",
             rawOutput.size(), expectedSize);
        
        // Return default zero keypoints if output is too small
        for (int k = 0; k < NUM_KP; k++) {
            keypoints[k] = {0.0f, 0.0f, 0.0f, k};
        }
        return keypoints;
    }
    
    // Pointers into concatenated output
    // SNPE concatenates in alphabetical tensor name order:
    //   simcc_x comes before simcc_y
    const float* simccX = rawOutput.data();              // [133, 576]
    const float* simccY = rawOutput.data() + simccXSize; // [133, 768]
    
    for (int k = 0; k < NUM_KP; k++) {
        // Get the 1D distributions for this keypoint
        const float* xDist = simccX + k * SIMCC_X_BINS;
        const float* yDist = simccY + k * SIMCC_Y_BINS;
        
        // Find argmax for x and y coordinates
        int xIdx, yIdx;
        float xConf, yConf;
        findArgmax(xDist, SIMCC_X_BINS, xIdx, xConf);
        findArgmax(yDist, SIMCC_Y_BINS, yIdx, yConf);
        
        // Convert bin index to pixel coordinate in model input space
        // SimCC uses 2× resolution, so divide by 2
        float pixelX = static_cast<float>(xIdx) / 2.0f;
        float pixelY = static_cast<float>(yIdx) / 2.0f;
        
        // Normalize to [0, 1] within the model input
        float normX = pixelX / static_cast<float>(INPUT_W);
        float normY = pixelY / static_cast<float>(INPUT_H);
        
        // Map from model input space to bounding box in original image
        float imgX = bboxX + normX * bboxW;
        float imgY = bboxY + normY * bboxH;
        
        // Clamp to [0, 1]
        imgX = std::max(0.0f, std::min(1.0f, imgX));
        imgY = std::max(0.0f, std::min(1.0f, imgY));
        
        // Combined confidence from both x and y predictions
        float conf = std::min(xConf, yConf);
        
        keypoints[k] = {imgX, imgY, conf, k};
    }
    
    int validCount = 0;
    for (const auto& kp : keypoints) {
        if (kp.confidence >= confThreshold_) validCount++;
    }
    LOGI("Pose estimation (SimCC): %d/%d keypoints above threshold", validCount, NUM_KP);
    
    return keypoints;
}

} // namespace fitsense

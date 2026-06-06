/**
 * @file person_detector.cpp
 * @brief YoloNAS person detection post-processing implementation
 * 
 * Processes raw YoloNAS-S output tensors to extract person bounding boxes
 * with Non-Maximum Suppression (NMS) for duplicate removal.
 *
 * YoloNAS-S FP16 output format (SNPE concatenates all output tensors):
 *   [num_predictions(1)] [pred_boxes(N×4)] [pred_scores(N)] [pred_classes(N)]
 *   Boxes are in pixel coordinates relative to 640×640 input.
 */

#include "person_detector.h"
#include <android/log.h>
#include <algorithm>
#include <cmath>

#define LOG_TAG "FitSenseNPU"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, LOG_TAG, __VA_ARGS__)

namespace fitsense {

std::vector<BoundingBox> PersonDetector::processDetections(
    const std::vector<float>& rawOutput,
    int imgWidth, int imgHeight) {
    
    std::vector<BoundingBox> personDetections;
    
    if (rawOutput.empty()) {
        return personDetections;
    }

    // YoloNAS output is concatenated by SNPE in tensor name order:
    //   graph2_num_predictions [1,1] → 1 float
    //   graph2_pred_boxes [1,N,4]    → N*4 floats  (x1,y1,x2,y2 in pixel coords)
    //   graph2_pred_scores [1,N]     → N floats
    //   graph2_pred_classes [1,N]    → N floats
    //
    // Total size = 1 + N*4 + N + N = 1 + 6N
    // So N = (rawOutput.size() - 1) / 6

    if (rawOutput.size() < 7) {
        LOGW("YoloNAS output too small: %zu floats", rawOutput.size());
        return personDetections;
    }

    int numPredictions = static_cast<int>(rawOutput[0]);
    int maxN = (static_cast<int>(rawOutput.size()) - 1) / 6;
    
    if (numPredictions <= 0 || maxN <= 0) {
        LOGI("No detections from YoloNAS (numPred=%d)", numPredictions);
        return personDetections;
    }
    
    // Clamp to what's actually available in the buffer
    numPredictions = std::min(numPredictions, maxN);
    
    // Pointer offsets into the concatenated output
    const float* boxes   = rawOutput.data() + 1;              // N×4 floats
    const float* scores  = rawOutput.data() + 1 + maxN * 4;   // N floats
    const float* classes = rawOutput.data() + 1 + maxN * 5;   // N floats
    
    for (int i = 0; i < numPredictions; i++) {
        int classId = static_cast<int>(classes[i]);
        float confidence = scores[i];
        
        // Filter: only person class (COCO class 0) above threshold
        if (classId != 0 || confidence < confThreshold_) {
            continue;
        }
        
        // Extract box coordinates (pixel coords relative to inputSize_)
        float x1 = boxes[i * 4 + 0];
        float y1 = boxes[i * 4 + 1];
        float x2 = boxes[i * 4 + 2];
        float y2 = boxes[i * 4 + 3];
        
        // Normalize from pixel coords to [0, 1]
        x1 /= static_cast<float>(inputSize_);
        y1 /= static_cast<float>(inputSize_);
        x2 /= static_cast<float>(inputSize_);
        y2 /= static_cast<float>(inputSize_);
        
        // Clamp to valid range
        x1 = std::max(0.0f, std::min(1.0f, x1));
        y1 = std::max(0.0f, std::min(1.0f, y1));
        x2 = std::max(0.0f, std::min(1.0f, x2));
        y2 = std::max(0.0f, std::min(1.0f, y2));
        
        // Validate box dimensions
        if (x2 <= x1 || y2 <= y1) continue;
        float area = (x2 - x1) * (y2 - y1);
        if (area < 0.01f) continue;  // Skip tiny detections
        
        BoundingBox box;
        box.x1 = x1;
        box.y1 = y1;
        box.x2 = x2;
        box.y2 = y2;
        box.confidence = confidence;
        box.classId = classId;
        
        personDetections.push_back(box);
    }
    
    // Apply NMS to remove overlapping detections
    auto finalDetections = nonMaxSuppression(personDetections);
    
    LOGI("Person detection: %zu raw, %zu after NMS",
         personDetections.size(), finalDetections.size());
    
    return finalDetections;
}

BoundingBox PersonDetector::getBestPerson(
    const std::vector<BoundingBox>& detections) {
    if (detections.empty()) {
        return BoundingBox{0.0f, 0.0f, 0.0f, 0.0f, 0.0f, -1};
    }
    
    // Return detection with highest confidence
    return *std::max_element(detections.begin(), detections.end(),
        [](const BoundingBox& a, const BoundingBox& b) {
            return a.confidence < b.confidence;
        });
}

std::vector<BoundingBox> PersonDetector::nonMaxSuppression(
    std::vector<BoundingBox>& detections) {
    
    if (detections.empty()) return {};
    
    // Sort by confidence (descending)
    std::sort(detections.begin(), detections.end(),
        [](const BoundingBox& a, const BoundingBox& b) {
            return a.confidence > b.confidence;
        });
    
    std::vector<bool> suppressed(detections.size(), false);
    std::vector<BoundingBox> result;
    
    for (size_t i = 0; i < detections.size(); i++) {
        if (suppressed[i]) continue;
        
        result.push_back(detections[i]);
        
        for (size_t j = i + 1; j < detections.size(); j++) {
            if (suppressed[j]) continue;
            
            float iou = calculateIoU(detections[i], detections[j]);
            if (iou > nmsThreshold_) {
                suppressed[j] = true;
            }
        }
    }
    
    return result;
}

float PersonDetector::calculateIoU(const BoundingBox& a, const BoundingBox& b) {
    float interX1 = std::max(a.x1, b.x1);
    float interY1 = std::max(a.y1, b.y1);
    float interX2 = std::min(a.x2, b.x2);
    float interY2 = std::min(a.y2, b.y2);
    
    float interArea = std::max(0.0f, interX2 - interX1) *
                      std::max(0.0f, interY2 - interY1);
    
    float unionArea = a.area() + b.area() - interArea;
    
    if (unionArea <= 0.0f) return 0.0f;
    return interArea / unionArea;
}

} // namespace fitsense

#pragma once
/**
 * @file person_detector.h
 * @brief YoloNAS person detection post-processing
 */

#include <vector>
#include <string>

namespace fitsense {

struct BoundingBox {
    float x1, y1, x2, y2;  ///< Box coordinates (normalized 0-1)
    float confidence;        ///< Detection confidence
    int classId;            ///< Class ID (0 = person)
    
    float width() const { return x2 - x1; }
    float height() const { return y2 - y1; }
    float centerX() const { return (x1 + x2) / 2.0f; }
    float centerY() const { return (y1 + y2) / 2.0f; }
    float area() const { return width() * height(); }
};

class PersonDetector {
public:
    PersonDetector() = default;
    
    /**
     * Process raw YoloNAS output to extract person bounding boxes.
     * @param rawOutput Raw model output tensor data
     * @param outputSize Size of the raw output
     * @param imgWidth Original image width
     * @param imgHeight Original image height
     * @return Vector of detected person bounding boxes (sorted by confidence)
     */
    std::vector<BoundingBox> processDetections(
        const std::vector<float>& rawOutput,
        int imgWidth, int imgHeight);

    /**
     * Get the highest-confidence person detection.
     * @return Best person bounding box, or empty box if none found
     */
    BoundingBox getBestPerson(const std::vector<BoundingBox>& detections);

    void setConfidenceThreshold(float thresh) { confThreshold_ = thresh; }
    void setNmsThreshold(float thresh) { nmsThreshold_ = thresh; }

private:
    float confThreshold_ = 0.3f;   ///< Minimum detection confidence
    float nmsThreshold_ = 0.45f;   ///< NMS IoU threshold
    int inputSize_ = 640;          ///< YoloNAS input dimension
    
    /**
     * Non-Maximum Suppression to remove overlapping detections.
     */
    std::vector<BoundingBox> nonMaxSuppression(
        std::vector<BoundingBox>& detections);
    
    /**
     * Calculate Intersection over Union between two boxes.
     */
    float calculateIoU(const BoundingBox& a, const BoundingBox& b);
};

} // namespace fitsense

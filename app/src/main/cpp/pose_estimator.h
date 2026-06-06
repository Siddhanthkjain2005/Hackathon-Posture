#pragma once
/**
 * @file pose_estimator.h
 * @brief DWPose (SimCC) pose estimation post-processing
 *
 * Converts SimCC coordinate classification output from DWPose model
 * into 17 COCO keypoint coordinates mapped to original image space.
 *
 * DWPose outputs two tensors (concatenated by SNPE):
 *   simcc_x: [1, 133, 576] — x coordinate probability distributions
 *   simcc_y: [1, 133, 768] — y coordinate probability distributions
 * We use only the first 17 keypoints (COCO body keypoints).
 */

#include <vector>

namespace fitsense {

struct Keypoint2D {
    float x;            ///< X coordinate (normalized 0-1)
    float y;            ///< Y coordinate (normalized 0-1)
    float confidence;   ///< Keypoint confidence score
    int id;             ///< COCO keypoint index (0-16)
};

/// 17 COCO keypoint indices
enum COCOKeypoint {
    NOSE = 0,
    LEFT_EYE = 1, RIGHT_EYE = 2,
    LEFT_EAR = 3, RIGHT_EAR = 4,
    LEFT_SHOULDER = 5, RIGHT_SHOULDER = 6,
    LEFT_ELBOW = 7, RIGHT_ELBOW = 8,
    LEFT_WRIST = 9, RIGHT_WRIST = 10,
    LEFT_HIP = 11, RIGHT_HIP = 12,
    LEFT_KNEE = 13, RIGHT_KNEE = 14,
    LEFT_ANKLE = 15, RIGHT_ANKLE = 16,
    NUM_KEYPOINTS = 17
};

/// Bone connections for skeleton drawing
static const int SKELETON_CONNECTIONS[][2] = {
    {0, 1}, {0, 2}, {1, 3}, {2, 4},          // Head
    {5, 6}, {5, 7}, {7, 9}, {6, 8}, {8, 10}, // Arms
    {5, 11}, {6, 12}, {11, 12},               // Torso
    {11, 13}, {13, 15}, {12, 14}, {14, 16}    // Legs
};
static const int NUM_BONES = 16;

class PoseEstimator {
public:
    PoseEstimator() = default;
    
    /**
     * Process DWPose SimCC output to extract keypoint coordinates.
     *
     * The rawOutput contains concatenated simcc_x and simcc_y tensors:
     *   [simcc_x (133 × 576)] [simcc_y (133 × 768)]
     * Total: 133×576 + 133×768 = 76608 + 102144 = 178752 floats
     *
     * @param rawOutput Raw concatenated SimCC output data
     * @param bboxX Bounding box X in original image (normalized)
     * @param bboxY Bounding box Y in original image (normalized)
     * @param bboxW Bounding box width (normalized)
     * @param bboxH Bounding box height (normalized)
     * @param origWidth Original image width
     * @param origHeight Original image height
     * @return Vector of 17 keypoints mapped to original image coordinates
     */
    std::vector<Keypoint2D> processSimCC(
        const std::vector<float>& rawOutput,
        float bboxX, float bboxY, float bboxW, float bboxH,
        int origWidth, int origHeight);

    void setConfidenceThreshold(float thresh) { confThreshold_ = thresh; }

private:
    // DWPose whole-body model outputs 133 keypoints; we use first 17 (COCO body)
    static const int TOTAL_KP = 133;   // Total keypoints in whole-body model
    static const int NUM_KP = 17;      // COCO body keypoints we use
    static const int SIMCC_X_BINS = 576;  // 2 × input_width (288)
    static const int SIMCC_Y_BINS = 768;  // 2 × input_height (384)
    static const int INPUT_W = 288;    // Model input width
    static const int INPUT_H = 384;    // Model input height
    float confThreshold_ = 0.3f;
    
    /**
     * Find the argmax and its softmax confidence in a 1D distribution.
     */
    void findArgmax(const float* data, int size, int& idx, float& confidence);
};

} // namespace fitsense

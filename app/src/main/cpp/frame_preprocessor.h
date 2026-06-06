#pragma once
/**
 * @file frame_preprocessor.h
 * @brief Image preprocessing for YoloNAS and HRNet inference
 */

#include <vector>

namespace fitsense {

class FramePreprocessor {
public:
    FramePreprocessor() = default;
    
    /**
     * Preprocess frame for YoloNAS person detection.
     * Resizes to 640×640, normalizes with ImageNet stats, CHW layout.
     */
    std::vector<float> preprocessForDetection(
        const float* rgbData, int width, int height);
    
    /**
     * Preprocess cropped person region for HRNet pose estimation.
     * Crops bbox, resizes to 384×288 (DWPose input), normalizes, CHW layout.
     */
    std::vector<float> preprocessForPose(
        const float* rgbData, int width, int height,
        float bboxX1, float bboxY1, float bboxX2, float bboxY2);
    
    /**
     * Convert pixel coordinates from model space back to original image.
     */
    static void mapToOriginal(float& x, float& y,
                               float bboxX, float bboxY,
                               float bboxW, float bboxH);

private:
    /// ImageNet normalization parameters
    static constexpr float MEAN_R = 0.485f, MEAN_G = 0.456f, MEAN_B = 0.406f;
    static constexpr float STD_R = 0.229f, STD_G = 0.224f, STD_B = 0.225f;
    
    /// Model input dimensions
    static const int DET_SIZE = 640;   // YoloNAS-S FP16 input
    static const int POSE_H = 384;     // DWPose height
    static const int POSE_W = 288;     // DWPose width
    
    /**
     * Bilinear interpolation resize + normalize + CHW conversion.
     */
    std::vector<float> resizeNormalizeCHW(
        const float* rgbData, int srcW, int srcH,
        int dstW, int dstH,
        int cropX, int cropY, int cropW, int cropH);
};

} // namespace fitsense

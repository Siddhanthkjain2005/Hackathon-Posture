/**
 * @file frame_preprocessor.cpp
 * @brief Image preprocessing for AI model inference
 * 
 * Handles resize, crop, normalization (ImageNet stats), and 
 * HWC→CHW layout conversion for YoloNAS and HRNet models.
 */

#include "frame_preprocessor.h"
#include <android/log.h>
#include <algorithm>
#include <cmath>
#include <cstring>

#define LOG_TAG "FitSenseNPU"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)

namespace fitsense {

std::vector<float> FramePreprocessor::resizeNormalizeCHW(
    const float* rgbData, int srcW, int srcH,
    int dstW, int dstH,
    int cropX, int cropY, int cropW, int cropH) {
    
    // Output: CHW format [3, dstH, dstW]
    const int channelSize = dstH * dstW;
    std::vector<float> output(3 * channelSize);
    
    float* rChannel = output.data();
    float* gChannel = output.data() + channelSize;
    float* bChannel = output.data() + 2 * channelSize;
    
    const float means[3] = {MEAN_R, MEAN_G, MEAN_B};
    const float stds[3] = {STD_R, STD_G, STD_B};
    
    for (int y = 0; y < dstH; y++) {
        for (int x = 0; x < dstW; x++) {
            // Map destination pixel to source crop region (bilinear)
            float srcXf = cropX + (static_cast<float>(x) + 0.5f) * 
                          cropW / dstW - 0.5f;
            float srcYf = cropY + (static_cast<float>(y) + 0.5f) * 
                          cropH / dstH - 0.5f;
            
            // Clamp to source bounds
            srcXf = std::max(0.0f, std::min(srcXf, static_cast<float>(srcW - 1)));
            srcYf = std::max(0.0f, std::min(srcYf, static_cast<float>(srcH - 1)));
            
            // Bilinear interpolation
            int x0 = static_cast<int>(srcXf);
            int y0 = static_cast<int>(srcYf);
            int x1 = std::min(x0 + 1, srcW - 1);
            int y1 = std::min(y0 + 1, srcH - 1);
            float xFrac = srcXf - x0;
            float yFrac = srcYf - y0;
            
            for (int c = 0; c < 3; c++) {
                float v00 = rgbData[(y0 * srcW + x0) * 3 + c];
                float v10 = rgbData[(y0 * srcW + x1) * 3 + c];
                float v01 = rgbData[(y1 * srcW + x0) * 3 + c];
                float v11 = rgbData[(y1 * srcW + x1) * 3 + c];
                
                float value = v00 * (1 - xFrac) * (1 - yFrac) +
                              v10 * xFrac * (1 - yFrac) +
                              v01 * (1 - xFrac) * yFrac +
                              v11 * xFrac * yFrac;
                
                // Normalize: pixel [0, 255] → [0, 1] → ImageNet normalized
                value = value / 255.0f;
                value = (value - means[c]) / stds[c];
                
                int outIdx = y * dstW + x;
                if (c == 0) rChannel[outIdx] = value;
                else if (c == 1) gChannel[outIdx] = value;
                else bChannel[outIdx] = value;
            }
        }
    }
    
    return output;
}

std::vector<float> FramePreprocessor::preprocessForDetection(
    const float* rgbData, int width, int height) {
    
    // Output: CHW format [3, DET_SIZE, DET_SIZE]
    const int channelSize = DET_SIZE * DET_SIZE;
    std::vector<float> output(3 * channelSize);
    
    float* rChannel = output.data();
    float* gChannel = output.data() + channelSize;
    float* bChannel = output.data() + 2 * channelSize;
    
    for (int y = 0; y < DET_SIZE; y++) {
        for (int x = 0; x < DET_SIZE; x++) {
            // Map destination pixel to source frame (bilinear)
            float srcXf = (static_cast<float>(x) + 0.5f) * width / DET_SIZE - 0.5f;
            float srcYf = (static_cast<float>(y) + 0.5f) * height / DET_SIZE - 0.5f;
            
            srcXf = std::max(0.0f, std::min(srcXf, static_cast<float>(width - 1)));
            srcYf = std::max(0.0f, std::min(srcYf, static_cast<float>(height - 1)));
            
            int x0 = static_cast<int>(srcXf);
            int y0 = static_cast<int>(srcYf);
            int x1 = std::min(x0 + 1, width - 1);
            int y1 = std::min(y0 + 1, height - 1);
            float xFrac = srcXf - x0;
            float yFrac = srcYf - y0;
            
            for (int c = 0; c < 3; c++) {
                float v00 = rgbData[(y0 * width + x0) * 3 + c];
                float v10 = rgbData[(y0 * width + x1) * 3 + c];
                float v01 = rgbData[(y1 * width + x0) * 3 + c];
                float v11 = rgbData[(y1 * width + x1) * 3 + c];
                
                float value = v00 * (1 - xFrac) * (1 - yFrac) +
                              v10 * xFrac * (1 - yFrac) +
                              v01 * (1 - xFrac) * yFrac +
                              v11 * xFrac * yFrac;
                
                // Normalization: only scale to [0, 1] for YoloNAS
                value = value / 255.0f;
                
                int outIdx = y * DET_SIZE + x;
                if (c == 0) rChannel[outIdx] = value;
                else if (c == 1) gChannel[outIdx] = value;
                else bChannel[outIdx] = value;
            }
        }
    }
    
    return output;
}

std::vector<float> FramePreprocessor::preprocessForPose(
    const float* rgbData, int width, int height,
    float bboxX1, float bboxY1, float bboxX2, float bboxY2) {
    
    // Convert normalized bbox to pixel coordinates
    int cropX = static_cast<int>(bboxX1 * width);
    int cropY = static_cast<int>(bboxY1 * height);
    int cropW = static_cast<int>((bboxX2 - bboxX1) * width);
    int cropH = static_cast<int>((bboxY2 - bboxY1) * height);
    
    // Expand bbox by 20% for better pose coverage
    int expandX = static_cast<int>(cropW * 0.1f);
    int expandY = static_cast<int>(cropH * 0.1f);
    cropX = std::max(0, cropX - expandX);
    cropY = std::max(0, cropY - expandY);
    cropW = std::min(width - cropX, cropW + 2 * expandX);
    cropH = std::min(height - cropY, cropH + 2 * expandY);
    
    // Ensure valid crop
    cropW = std::max(1, cropW);
    cropH = std::max(1, cropH);
    
    // Resize cropped region to DWPose input (384×288)
    return resizeNormalizeCHW(rgbData, width, height,
                              POSE_W, POSE_H,
                              cropX, cropY, cropW, cropH);
}

void FramePreprocessor::mapToOriginal(float& x, float& y,
                                       float bboxX, float bboxY,
                                       float bboxW, float bboxH) {
    x = bboxX + x * bboxW;
    y = bboxY + y * bboxH;
}

} // namespace fitsense

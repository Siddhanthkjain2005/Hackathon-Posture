#pragma once
/**
 * @file snpe_inference.h
 * @brief Core SNPE inference wrapper for Qualcomm Hexagon NPU
 * 
 * Provides a C++ class that manages DLC model loading, runtime selection
 * (NPU/GPU/CPU fallback), and inference execution via the SNPE SDK.
 * 
 * Part of FitSense Rehab Coach — Qualcomm QIDK Hackathon
 */

#include <string>
#include <vector>
#include <memory>
#include <chrono>

namespace fitsense {

/**
 * Supported inference runtimes, in order of preference.
 */
enum class Runtime {
    NPU,   // Hexagon HTP — best performance for INT8
    GPU,   // Adreno GPU
    CPU    // Kryo CPU — fallback
};

/**
 * Result of a single inference execution.
 */
struct InferenceResult {
    std::vector<float> output;     ///< Raw output tensor data
    float latencyMs;               ///< Inference latency in milliseconds
    bool success;                  ///< Whether inference completed successfully
    std::string runtimeUsed;       ///< Actual runtime used (after fallback)
};

/**
 * @class SNPEInference
 * @brief Manages SNPE model lifecycle and inference execution.
 * 
 * Usage:
 *   SNPEInference model;
 *   model.initialize("/path/to/model.dlc", Runtime::NPU);
 *   auto result = model.execute(inputData, {1, 3, 640, 640});
 */
class SNPEInference {
public:
    SNPEInference();
    ~SNPEInference();

    // Non-copyable, movable
    SNPEInference(const SNPEInference&) = delete;
    SNPEInference& operator=(const SNPEInference&) = delete;
    SNPEInference(SNPEInference&&) noexcept;
    SNPEInference& operator=(SNPEInference&&) noexcept;

    /**
     * Initialize the model from a DLC file.
     * @param dlcPath Path to the quantized DLC model file
     * @param preferredRuntime Preferred runtime (will fallback if unavailable)
     * @return true if initialization succeeded
     */
    bool initialize(const std::string& dlcPath, Runtime preferredRuntime);

    /**
     * Execute inference on input data.
     * @param inputData Preprocessed input tensor (flattened)
     * @param inputShape Shape of input tensor {batch, channels, height, width}
     * @return InferenceResult with output data and timing
     */
    InferenceResult execute(const std::vector<float>& inputData,
                            const std::vector<size_t>& inputShape);

    /**
     * Get the latency of the last inference call.
     */
    float getLastLatencyMs() const { return lastLatencyMs_; }

    /**
     * Get the name of the active runtime.
     */
    std::string getRuntimeName() const;

    /**
     * Check if the model is initialized and ready.
     */
    bool isReady() const { return initialized_; }

    /**
     * Release all resources.
     */
    void release();

private:
    struct Impl;
    std::unique_ptr<Impl> impl_;
    
    bool initialized_ = false;
    float lastLatencyMs_ = 0.0f;
    Runtime activeRuntime_ = Runtime::CPU;
    std::string modelPath_;

    /**
     * Try to initialize with fallback chain: NPU → GPU → CPU
     */
    bool initializeWithFallback(Runtime preferred);
};

} // namespace fitsense

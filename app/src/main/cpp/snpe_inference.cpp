/**
 * @file snpe_inference.cpp
 * @brief SNPE inference implementation for Qualcomm Hexagon NPU
 * 
 * Implements the SNPEInference class that wraps the Qualcomm SNPE SDK
 * for loading quantized DLC models and running inference on the 
 * Hexagon NPU with automatic fallback to GPU/CPU.
 * 
 * Part of FitSense Rehab Coach — Qualcomm QIDK Hackathon
 */

#include "snpe_inference.h"
#include "SNPE/SNPE.hpp"
#include "SNPE/SNPEBuilder.hpp"
#include "SNPE/SNPEFactory.hpp"
#include "DlSystem/ITensor.hpp"
#include "DlSystem/IBufferAttributes.hpp"
#include "DlSystem/IUserBufferFactory.hpp"
#include "DlSystem/UserBufferMap.hpp"
#include "DlSystem/TensorMap.hpp"
#include "DlSystem/DlError.hpp"
#include "DlSystem/RuntimeList.hpp"
#include "DlSystem/PlatformConfig.hpp"
#include "DlSystem/StringList.hpp"
#include "DlContainer/IDlContainer.hpp"

#include <android/log.h>
#include <algorithm>
#include <numeric>
#include <cstring>
#include <unordered_map>

#define LOG_TAG "FitSenseNPU"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace fitsense {

// ============================================================================
// Implementation details (PIMPL pattern)
// ============================================================================
struct SNPEInference::Impl {
    std::unique_ptr<zdl::SNPE::SNPE> snpe;
    std::unique_ptr<zdl::DlContainer::IDlContainer> container;
    zdl::DlSystem::Runtime_t snpeRuntime = zdl::DlSystem::Runtime_t::CPU;
    zdl::DlSystem::UserBufferMap inputUserBufferMap;
    zdl::DlSystem::UserBufferMap outputUserBufferMap;
    std::unordered_map<std::string, std::vector<float>> inputBuffers;
    std::unordered_map<std::string, std::vector<float>> outputBuffers;
    std::unordered_map<std::string, zdl::DlSystem::IUserBuffer*> outputUserBuffersByName;
    std::vector<std::unique_ptr<zdl::DlSystem::IUserBuffer>> ownedInputUserBuffers;
    std::vector<std::unique_ptr<zdl::DlSystem::IUserBuffer>> ownedOutputUserBuffers;
    std::vector<std::string> inputNames;
    std::vector<std::string> outputNames;
    bool usingUserBuffers = false;
};

// ============================================================================
// Constructor / Destructor / Move
// ============================================================================
SNPEInference::SNPEInference() = default;

SNPEInference::~SNPEInference() {
    release();
}

SNPEInference::SNPEInference(SNPEInference&& other) noexcept
    : impl_(std::move(other.impl_)),
      initialized_(other.initialized_),
      lastLatencyMs_(other.lastLatencyMs_),
      activeRuntime_(other.activeRuntime_),
      modelPath_(std::move(other.modelPath_)) {
    other.initialized_ = false;
}

SNPEInference& SNPEInference::operator=(SNPEInference&& other) noexcept {
    if (this != &other) {
        release();
        impl_ = std::move(other.impl_);
        initialized_ = other.initialized_;
        lastLatencyMs_ = other.lastLatencyMs_;
        activeRuntime_ = other.activeRuntime_;
        modelPath_ = std::move(other.modelPath_);
        other.initialized_ = false;
    }
    return *this;
}

// ============================================================================
// Runtime conversion helpers
// ============================================================================
static zdl::DlSystem::Runtime_t toSnpeRuntime(Runtime rt) {
    switch (rt) {
        case Runtime::NPU: return zdl::DlSystem::Runtime_t::DSP;
        case Runtime::GPU: return zdl::DlSystem::Runtime_t::GPU;
        case Runtime::CPU: return zdl::DlSystem::Runtime_t::CPU;
        default: return zdl::DlSystem::Runtime_t::CPU;
    }
}

static const char* runtimeToString(Runtime rt) {
    switch (rt) {
        case Runtime::NPU: return "NPU (Hexagon HTP)";
        case Runtime::GPU: return "GPU (Adreno)";
        case Runtime::CPU: return "CPU (Kryo)";
        default: return "Unknown";
    }
}

static bool isRuntimeAvailableFor(Runtime rt, zdl::DlSystem::Runtime_t snpeRt) {
    if (rt == Runtime::NPU) {
        bool unsignedPdAvailable = zdl::SNPE::SNPEFactory::isRuntimeAvailable(
            snpeRt,
            zdl::DlSystem::RuntimeCheckOption_t::UNSIGNEDPD_CHECK
        );
        bool signedPdAvailable = zdl::SNPE::SNPEFactory::isRuntimeAvailable(snpeRt);
        LOGI("NPU runtime check: unsignedPD=%s signedPD=%s",
             unsignedPdAvailable ? "present" : "absent",
             signedPdAvailable ? "present" : "absent");
        return unsignedPdAvailable || signedPdAvailable;
    }
    return zdl::SNPE::SNPEFactory::isRuntimeAvailable(snpeRt);
}

static std::unique_ptr<zdl::SNPE::SNPE> buildSnpeInstance(
    zdl::DlContainer::IDlContainer* container,
    zdl::DlSystem::Runtime_t snpeRt,
    const char* platformOptions) {

    zdl::SNPE::SNPEBuilder builder(container);
    zdl::DlSystem::RuntimeList runtimeList;
    runtimeList.add(snpeRt);

    zdl::DlSystem::StringList outputLayers;
    builder.setOutputLayers(outputLayers)
        .setPerformanceProfile(zdl::DlSystem::PerformanceProfile_t::BURST)
        .setExecutionPriorityHint(zdl::DlSystem::ExecutionPriorityHint_t::HIGH)
        .setRuntimeProcessorOrder(runtimeList)
        .setUseUserSuppliedBuffers(true)
        .setInitCacheMode(false)
        .setTimeOut(60ULL * 1000ULL * 1000ULL)
        .setUnconsumedTensorsAsOutputs(true);

    if (platformOptions && platformOptions[0] != '\0') {
        zdl::DlSystem::PlatformConfig platformConfig;
        bool setSuccess = platformConfig.setPlatformOptions(platformOptions);
        bool isValid = setSuccess && platformConfig.isOptionsValid();
        LOGI("DSP platform options '%s': set=%s valid=%s",
             platformOptions,
             setSuccess ? "true" : "false",
             isValid ? "true" : "false");
        if (setSuccess) {
            builder.setPlatformConfig(platformConfig);
        }
    }

    return builder.build();
}

static size_t tensorElementCount(const zdl::DlSystem::TensorShape& shape) {
    size_t elementCount = 1;
    for (size_t dimIndex = 0; dimIndex < shape.rank(); dimIndex++) {
        elementCount *= shape[dimIndex];
    }
    return elementCount;
}

static zdl::DlSystem::TensorShape tightFloatStridesFor(
    const zdl::DlSystem::TensorShape& shape) {
    std::vector<size_t> strides(shape.rank(), sizeof(float));
    size_t currentStride = sizeof(float);
    for (size_t dimIndex = shape.rank(); dimIndex > 1; dimIndex--) {
        currentStride *= shape[dimIndex - 1];
        strides[dimIndex - 2] = currentStride;
    }
    return zdl::DlSystem::TensorShape(strides.data(), strides.size());
}

static bool createFloatUserBuffer(
    zdl::SNPE::SNPE* snpe,
    zdl::DlSystem::UserBufferMap& userBufferMap,
    std::unordered_map<std::string, std::vector<float>>& applicationBuffers,
    std::vector<std::unique_ptr<zdl::DlSystem::IUserBuffer>>& ownedUserBuffers,
    std::unordered_map<std::string, zdl::DlSystem::IUserBuffer*>* userBuffersByName,
    const std::string& tensorName) {

    auto attributesOpt = snpe->getInputOutputBufferAttributes(tensorName.c_str());
    if (!attributesOpt) {
        LOGE("Failed to get attributes for tensor %s", tensorName.c_str());
        return false;
    }

    const auto& shape = (*attributesOpt)->getDims();
    const size_t elementCount = tensorElementCount(shape);
    const size_t byteSize = elementCount * sizeof(float);
    applicationBuffers[tensorName] = std::vector<float>(elementCount);

    auto strides = tightFloatStridesFor(shape);
    zdl::DlSystem::UserBufferEncodingFloat floatEncoding;
    auto& userBufferFactory = zdl::SNPE::SNPEFactory::getUserBufferFactory();
    auto userBuffer = userBufferFactory.createUserBuffer(
        applicationBuffers[tensorName].data(),
        byteSize,
        strides,
        &floatEncoding);

    if (!userBuffer) {
        LOGE("Failed to create user buffer for %s", tensorName.c_str());
        return false;
    }

    LOGI("Created user buffer %s: elements=%zu bytes=%zu rank=%zu",
         tensorName.c_str(), elementCount, byteSize, shape.rank());

    auto* userBufferPtr = userBuffer.get();
    if (userBufferMap.add(tensorName.c_str(), userBufferPtr) != zdl::DlSystem::ErrorCode::NONE) {
        LOGE("Failed to add user buffer map entry for %s", tensorName.c_str());
        return false;
    }

    ownedUserBuffers.push_back(std::move(userBuffer));
    if (userBuffersByName) {
        (*userBuffersByName)[tensorName] = userBufferPtr;
    }
    return true;
}

static bool createUserBufferMaps(
    zdl::SNPE::SNPE* snpe,
    zdl::DlSystem::UserBufferMap& inputUserBufferMap,
    zdl::DlSystem::UserBufferMap& outputUserBufferMap,
    std::unordered_map<std::string, std::vector<float>>& inputBuffers,
    std::unordered_map<std::string, std::vector<float>>& outputBuffers,
    std::unordered_map<std::string, zdl::DlSystem::IUserBuffer*>& outputUserBuffersByName,
    std::vector<std::unique_ptr<zdl::DlSystem::IUserBuffer>>& ownedInputUserBuffers,
    std::vector<std::unique_ptr<zdl::DlSystem::IUserBuffer>>& ownedOutputUserBuffers,
    std::vector<std::string>& inputNames,
    std::vector<std::string>& outputNames) {

    inputUserBufferMap.clear();
    outputUserBufferMap.clear();
    inputBuffers.clear();
    outputBuffers.clear();
    outputUserBuffersByName.clear();
    ownedInputUserBuffers.clear();
    ownedOutputUserBuffers.clear();
    inputNames.clear();
    outputNames.clear();

    const auto& inputNamesOpt = snpe->getInputTensorNames();
    if (!inputNamesOpt || (*inputNamesOpt).size() == 0) {
        LOGE("No input tensor names available for user buffers");
        return false;
    }
    for (const char* inputName : *inputNamesOpt) {
        inputNames.emplace_back(inputName);
        if (!createFloatUserBuffer(
                snpe,
                inputUserBufferMap,
                inputBuffers,
                ownedInputUserBuffers,
                nullptr,
                inputName)) {
            return false;
        }
    }

    const auto& outputNamesOpt = snpe->getOutputTensorNames();
    if (!outputNamesOpt || (*outputNamesOpt).size() == 0) {
        LOGE("No output tensor names available for user buffers");
        return false;
    }
    for (const char* outputName : *outputNamesOpt) {
        outputNames.emplace_back(outputName);
        if (!createFloatUserBuffer(
                snpe,
                outputUserBufferMap,
                outputBuffers,
                ownedOutputUserBuffers,
                &outputUserBuffersByName,
                outputName)) {
            return false;
        }
    }

    return true;
}

// ============================================================================
// Initialization
// ============================================================================
bool SNPEInference::initialize(const std::string& dlcPath, Runtime preferredRuntime) {
    modelPath_ = dlcPath;
    impl_ = std::make_unique<Impl>();
    
    LOGI("Loading DLC model: %s", dlcPath.c_str());

    // Step 1: Open the DLC container
    impl_->container = zdl::DlContainer::IDlContainer::open(dlcPath);
    if (!impl_->container) {
        LOGE("Failed to open DLC container: %s", dlcPath.c_str());
        return false;
    }
    LOGI("DLC container loaded successfully");

    // Step 2: Initialize with runtime fallback
    if (!initializeWithFallback(preferredRuntime)) {
        LOGE("Failed to initialize SNPE on any runtime");
        return false;
    }

    initialized_ = true;
    LOGI("SNPE initialized successfully on %s for model: %s",
         runtimeToString(activeRuntime_), dlcPath.c_str());
    return true;
}

bool SNPEInference::initializeWithFallback(Runtime preferred) {
    std::vector<Runtime> fallbackChain;
    
    switch (preferred) {
        case Runtime::NPU:
            fallbackChain = {Runtime::NPU};
            break;
        case Runtime::GPU:
            fallbackChain = {Runtime::GPU, Runtime::CPU};
            break;
        case Runtime::CPU:
            fallbackChain = {Runtime::CPU};
            break;
    }

    for (auto rt : fallbackChain) {
        auto snpeRt = toSnpeRuntime(rt);

        // Check runtime availability
        if (!isRuntimeAvailableFor(rt, snpeRt)) {
            LOGW("Runtime %s not available, trying next...", runtimeToString(rt));
            continue;
        }

        std::vector<const char*> platformAttempts = {""};
        if (rt == Runtime::NPU) {
            platformAttempts = {
                "useAdaptivePD:ON",
                "unsignedPD:ON",
                "useAdaptivePD:ON;unsignedPD:ON",
                ""
            };
        }

        for (const char* platformOptions : platformAttempts) {
            LOGI("Building SNPE on %s with platform options: %s",
                 runtimeToString(rt),
                 platformOptions[0] == '\0' ? "<none>" : platformOptions);

            impl_->snpe = buildSnpeInstance(impl_->container.get(), snpeRt, platformOptions);
            if (impl_->snpe) {
                if (!createUserBufferMaps(
                        impl_->snpe.get(),
                        impl_->inputUserBufferMap,
                        impl_->outputUserBufferMap,
                        impl_->inputBuffers,
                        impl_->outputBuffers,
                        impl_->outputUserBuffersByName,
                        impl_->ownedInputUserBuffers,
                        impl_->ownedOutputUserBuffers,
                        impl_->inputNames,
                        impl_->outputNames)) {
                    LOGW("Failed to create user buffers for %s with options '%s'",
                         runtimeToString(rt),
                         platformOptions[0] == '\0' ? "<none>" : platformOptions);
                    impl_->snpe.reset();
                    continue;
                }
                impl_->usingUserBuffers = true;
                activeRuntime_ = rt;
                impl_->snpeRuntime = snpeRt;
                LOGI("Successfully built SNPE on %s with platform options: %s",
                     runtimeToString(rt),
                     platformOptions[0] == '\0' ? "<none>" : platformOptions);
                return true;
            }

            const char* lastError = zdl::SNPE::SNPEFactory::getLastError();
            LOGW("Failed to build SNPE on %s with options '%s'. Last SNPE error: %s",
                 runtimeToString(rt),
                 platformOptions[0] == '\0' ? "<none>" : platformOptions,
                 lastError ? lastError : "<none>");
        }
        
        LOGW("Failed to build SNPE on %s, trying next...", runtimeToString(rt));
    }

    return false;
}

// ============================================================================
// Inference Execution
// ============================================================================
InferenceResult SNPEInference::execute(const std::vector<float>& inputData,
                                        const std::vector<size_t>& inputShape) {
    InferenceResult result;
    result.success = false;
    result.runtimeUsed = getRuntimeName();

    if (!initialized_ || !impl_ || !impl_->snpe) {
        LOGE("SNPE not initialized, cannot execute");
        return result;
    }

    auto startTime = std::chrono::high_resolution_clock::now();

    if (impl_->usingUserBuffers) {
        if (impl_->inputNames.empty()) {
            LOGE("No input user buffers found");
            return result;
        }

        auto inputBufferIt = impl_->inputBuffers.find(impl_->inputNames.front());
        if (inputBufferIt == impl_->inputBuffers.end()) {
            LOGE("Input user buffer storage missing for %s", impl_->inputNames.front().c_str());
            return result;
        }
        if (inputBufferIt->second.size() != inputData.size()) {
            LOGE("Input data size mismatch for %s: expected %zu, got %zu",
                 impl_->inputNames.front().c_str(),
                 inputBufferIt->second.size(),
                 inputData.size());
            return result;
        }

        std::copy(inputData.begin(), inputData.end(), inputBufferIt->second.begin());

        bool execSuccess = impl_->snpe->execute(
            impl_->inputUserBufferMap,
            impl_->outputUserBufferMap);

        auto endTime = std::chrono::high_resolution_clock::now();
        lastLatencyMs_ = std::chrono::duration<float, std::milli>(
            endTime - startTime).count();
        result.latencyMs = lastLatencyMs_;

        if (!execSuccess) {
            auto errorCode = zdl::DlSystem::getLastErrorCode();
            const char* errorString = zdl::DlSystem::getLastErrorString();
            const char* factoryError = zdl::SNPE::SNPEFactory::getLastError();
            LOGE("SNPE inference execution failed on %s. code=%d error=%s factory=%s",
                 result.runtimeUsed.c_str(),
                 static_cast<int>(errorCode),
                 errorString ? errorString : "<none>",
                 factoryError ? factoryError : "<none>");
            return result;
        }

        for (const auto& outputName : impl_->outputNames) {
            auto outputBufferIt = impl_->outputBuffers.find(outputName);
            if (outputBufferIt == impl_->outputBuffers.end()) {
                continue;
            }

            size_t validFloatCount = outputBufferIt->second.size();
            auto userBufferIt = impl_->outputUserBuffersByName.find(outputName);
            if (userBufferIt != impl_->outputUserBuffersByName.end() && userBufferIt->second) {
                const size_t outputByteCount = userBufferIt->second->getOutputSize();
                const size_t capacityByteCount = outputBufferIt->second.size() * sizeof(float);
                if (outputByteCount > 0 && outputByteCount <= capacityByteCount) {
                    validFloatCount = outputByteCount / sizeof(float);
                } else if (outputByteCount > capacityByteCount) {
                    LOGW("Output %s needs %zu bytes but buffer has %zu bytes",
                         outputName.c_str(), outputByteCount, capacityByteCount);
                }
            }

            result.output.insert(result.output.end(),
                                 outputBufferIt->second.begin(),
                                 outputBufferIt->second.begin() + validFloatCount);
        }

        result.success = true;
        return result;
    }

    // Get input tensor names
    const auto& inputNames = impl_->snpe->getInputTensorNames();
    if (!inputNames || (*inputNames).size() == 0) {
        LOGE("No input tensor names found");
        return result;
    }

    // Create input tensor with the specified shape
    zdl::DlSystem::TensorShape shape;
    std::vector<size_t> shapeVec(inputShape.begin(), inputShape.end());
    shape = zdl::DlSystem::TensorShape(shapeVec.data(), shapeVec.size());

    auto inputTensor = zdl::SNPE::SNPEFactory::getTensorFactory()
        .createTensor(shape);
    if (!inputTensor) {
        LOGE("Failed to create input tensor");
        return result;
    }

    // Copy input data into tensor
    if (static_cast<size_t>(
            std::distance(inputTensor->begin(), inputTensor->end()))
        != inputData.size()) {
        LOGE("Input data size mismatch: expected %zu, got %zu",
             static_cast<size_t>(
                 std::distance(inputTensor->begin(), inputTensor->end())),
             inputData.size());
        return result;
    }
    std::copy(inputData.begin(), inputData.end(), inputTensor->begin());

    // Build input tensor map
    zdl::DlSystem::TensorMap inputMap;
    inputMap.add((*inputNames).at(0), inputTensor.get());

    // Execute inference
    zdl::DlSystem::TensorMap outputMap;
    bool execSuccess = impl_->snpe->execute(inputMap, outputMap);

    auto endTime = std::chrono::high_resolution_clock::now();
    lastLatencyMs_ = std::chrono::duration<float, std::milli>(
        endTime - startTime).count();
    result.latencyMs = lastLatencyMs_;

    if (!execSuccess) {
        auto errorCode = zdl::DlSystem::getLastErrorCode();
        const char* errorString = zdl::DlSystem::getLastErrorString();
        const char* factoryError = zdl::SNPE::SNPEFactory::getLastError();
        LOGE("SNPE inference execution failed on %s. code=%d error=%s factory=%s",
             result.runtimeUsed.c_str(),
             static_cast<int>(errorCode),
             errorString ? errorString : "<none>",
             factoryError ? factoryError : "<none>");
        return result;
    }

    // Collect output data from all output tensors
    auto outputNames = outputMap.getTensorNames();
    for (size_t i = 0; i < outputNames.size(); i++) {
        auto tensor = outputMap.getTensor(outputNames.at(i));
        if (tensor) {
            result.output.insert(result.output.end(),
                                 tensor->cbegin(), tensor->cend());
        }
    }

    result.success = true;
    return result;
}

// ============================================================================
// Utilities
// ============================================================================
std::string SNPEInference::getRuntimeName() const {
    return runtimeToString(activeRuntime_);
}

void SNPEInference::release() {
    if (impl_) {
        impl_->snpe.reset();
        impl_->container.reset();
        impl_.reset();
    }
    initialized_ = false;
    LOGI("SNPE resources released");
}

} // namespace fitsense

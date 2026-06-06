/**
 * @file benchmark.cpp
 * @brief Performance benchmarking implementation for Qualcomm NPU showcase
 */
#include "benchmark.h"
#include <android/log.h>
#include <algorithm>
#include <numeric>
#include <cmath>

#define LOG_TAG "FitSenseNPU"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)

namespace fitsense {

BenchmarkResult Benchmark::run(
    SNPEInference& model,
    const std::vector<float>& inputData,
    const std::vector<size_t>& inputShape,
    int warmupIterations,
    int iterations) {
    
    BenchmarkResult result;
    result.runtime = model.getRuntimeName();
    result.iterations = iterations;

    // Warmup phase — let the NPU scheduler stabilize
    LOGI("Benchmark warmup: %d iterations on %s", warmupIterations, result.runtime.c_str());
    for (int i = 0; i < warmupIterations; i++) {
        model.execute(inputData, inputShape);
    }

    // Measurement phase
    std::vector<float> latencies;
    latencies.reserve(iterations);

    LOGI("Benchmark measuring: %d iterations on %s", iterations, result.runtime.c_str());
    for (int i = 0; i < iterations; i++) {
        auto res = model.execute(inputData, inputShape);
        if (res.success) {
            latencies.push_back(res.latencyMs);
        }
    }

    if (latencies.empty()) {
        result.avgLatencyMs = 0;
        result.fps = 0;
        result.minLatencyMs = 0;
        result.maxLatencyMs = 0;
        result.p95LatencyMs = 0;
        return result;
    }

    // Calculate statistics
    std::sort(latencies.begin(), latencies.end());
    
    float sum = std::accumulate(latencies.begin(), latencies.end(), 0.0f);
    result.avgLatencyMs = sum / static_cast<float>(latencies.size());
    result.fps = 1000.0f / result.avgLatencyMs;
    result.minLatencyMs = latencies.front();
    result.maxLatencyMs = latencies.back();
    
    // P95 latency
    int p95Index = static_cast<int>(latencies.size() * 0.95f);
    p95Index = std::min(p95Index, static_cast<int>(latencies.size()) - 1);
    result.p95LatencyMs = latencies[p95Index];

    LOGI("Benchmark results [%s]: avg=%.2fms, fps=%.1f, min=%.2f, max=%.2f, p95=%.2f",
         result.runtime.c_str(), result.avgLatencyMs, result.fps,
         result.minLatencyMs, result.maxLatencyMs, result.p95LatencyMs);

    return result;
}

} // namespace fitsense

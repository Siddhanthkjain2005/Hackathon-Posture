#pragma once
/**
 * @file benchmark.h
 * @brief Performance benchmarking for CPU/GPU/NPU comparison
 */
#include "snpe_inference.h"
#include <vector>
#include <string>

namespace fitsense {

struct BenchmarkResult {
    std::string runtime;
    float avgLatencyMs;
    float fps;
    float minLatencyMs;
    float maxLatencyMs;
    float p95LatencyMs;
    int iterations;
};

class Benchmark {
public:
    /**
     * Run benchmark on a model with the given input data.
     * @param model Initialized SNPE model
     * @param inputData Sample input data
     * @param inputShape Input tensor shape
     * @param warmupIterations Warmup runs (not measured)
     * @param iterations Measured iterations
     */
    static BenchmarkResult run(
        SNPEInference& model,
        const std::vector<float>& inputData,
        const std::vector<size_t>& inputShape,
        int warmupIterations = 10,
        int iterations = 100);
};

} // namespace fitsense

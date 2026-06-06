#!/bin/bash
# benchmark_models.sh
# Runs on-device latency & throughput benchmarks via adb.

set -e

echo "============================================="
echo "FitSense Rehab Coach - On-Device Benchmark"
echo "============================================="

# Resolve paths relative to this script's location
SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
DEVICE_DIR="/data/local/tmp/fitsense_benchmarks"
ASSETS_DIR="$SCRIPT_DIR/../app/src/main/assets"

echo "Creating device directory..."
adb shell "mkdir -p $DEVICE_DIR"

echo "Pushing models to device..."
adb push "$ASSETS_DIR/yolonas_s_quantized.dlc" "$DEVICE_DIR/"
adb push "$ASSETS_DIR/hrnet_w32_quantized.dlc" "$DEVICE_DIR/"

echo "Running SNPE benchmarks on CPU runtime..."
adb shell "cd $DEVICE_DIR && snpe-net-run --container yolonas_s_quantized.dlc --use_cpu"
adb shell "cd $DEVICE_DIR && snpe-net-run --container hrnet_w32_quantized.dlc --use_cpu"

echo "Running SNPE benchmarks on DSP/HTP NPU runtime..."
adb shell "cd $DEVICE_DIR && snpe-net-run --container yolonas_s_quantized.dlc --use_dsp"
adb shell "cd $DEVICE_DIR && snpe-net-run --container hrnet_w32_quantized.dlc --use_dsp"

echo "Benchmark execution finished successfully!"

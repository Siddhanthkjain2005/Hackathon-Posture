#!/bin/bash
# quantize_models.sh
# Performs INT8 calibration quantization for Hexagon NPU execution.

set -e

echo "============================================="
echo "FitSense Rehab Coach - INT8 Quantization"
echo "============================================="

if [ -z "$SNPE_ROOT" ]; then
    echo "ERROR: SNPE_ROOT environment variable is not set."
    exit 1
fi

# Resolve paths relative to this script's location
SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
ASSETS_DIR="$SCRIPT_DIR/../app/src/main/assets"

if [ ! -f "$ASSETS_DIR/yolonas_s.dlc" ] || [ ! -f "$ASSETS_DIR/hrnet_w32.dlc" ]; then
    echo "ERROR: DLC files not found in $ASSETS_DIR"
    echo "Run ./convert_models.sh first."
    exit 1
fi

echo "[1/2] Quantizing YoloNAS-S..."
snpe-dlc-quantize \
    --input_dlc "$ASSETS_DIR/yolonas_s.dlc" \
    --input_list "$ASSETS_DIR/calibration_list_detector.txt" \
    --output_dlc "$ASSETS_DIR/yolonas_s_quantized.dlc" \
    --enable_hta

echo "[2/2] Quantizing HRNet/DWPose..."
snpe-dlc-quantize \
    --input_dlc "$ASSETS_DIR/hrnet_w32.dlc" \
    --input_list "$ASSETS_DIR/calibration_list_pose.txt" \
    --output_dlc "$ASSETS_DIR/hrnet_w32_quantized.dlc" \
    --enable_hta

echo ""
echo "Quantization finished! Output files are ready for Hexagon NPU."
ls -lh "$ASSETS_DIR"/*_quantized.dlc

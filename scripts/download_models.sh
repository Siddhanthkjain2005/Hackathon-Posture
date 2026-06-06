#!/bin/bash
# download_models.sh
# Downloads pre-trained ONNX models for FitSense Rehab Coach.
# Uses curl (available on macOS and Ubuntu) — no Python dependencies needed.

set -e

echo "============================================="
echo "FitSense Rehab Coach - Model Downloader"
echo "============================================="

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
MODELS_DIR="$SCRIPT_DIR/../models"
mkdir -p "$MODELS_DIR"

# ─────────────────────────────────────────────────
# 1. Download YoloNAS-S (Person Detector) — FP16 ONNX
# Source: hr16/yolo-nas-fp16 on Hugging Face (public, no login required)
# ─────────────────────────────────────────────────
YOLO_FILE="$MODELS_DIR/yolonas_s.onnx"
YOLO_URL="https://huggingface.co/hr16/yolo-nas-fp16/resolve/main/yolo_nas_s_fp16.onnx"

if [ -f "$YOLO_FILE" ] && [ -s "$YOLO_FILE" ]; then
    echo "[1/2] yolonas_s.onnx already exists. Skipping."
else
    echo "[1/2] Downloading YoloNAS-S ONNX (~24 MB)..."
    curl -L \
         -H "User-Agent: Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7)" \
         --progress-bar \
         -o "$YOLO_FILE" \
         "$YOLO_URL"

    if [ -f "$YOLO_FILE" ] && [ -s "$YOLO_FILE" ]; then
        echo "    ✅ Saved to: $YOLO_FILE ($(du -h "$YOLO_FILE" | cut -f1))"
    else
        echo "    ❌ Download failed. Please download manually from:"
        echo "       $YOLO_URL"
        echo "       Save it as: $YOLO_FILE"
    fi
fi

# ─────────────────────────────────────────────────
# 2. Download HRNet Pose (Joint Estimator) — ONNX
# Source: yzd-v/DWPose on Hugging Face (public, no login required)
# This is an HRNet-based whole-body pose estimator.
# ─────────────────────────────────────────────────
HRNET_FILE="$MODELS_DIR/hrnet_w32.onnx"
HRNET_URL="https://huggingface.co/yzd-v/DWPose/resolve/main/dw-ll_ucoco_384.onnx"

if [ -f "$HRNET_FILE" ] && [ -s "$HRNET_FILE" ]; then
    echo "[2/2] hrnet_w32.onnx already exists. Skipping."
else
    echo "[2/2] Downloading HRNet Pose ONNX (~60 MB)..."
    curl -L \
         -H "User-Agent: Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7)" \
         --progress-bar \
         -o "$HRNET_FILE" \
         "$HRNET_URL"

    if [ -f "$HRNET_FILE" ] && [ -s "$HRNET_FILE" ]; then
        echo "    ✅ Saved to: $HRNET_FILE ($(du -h "$HRNET_FILE" | cut -f1))"
    else
        echo "    ❌ Download failed. Please download manually from:"
        echo "       $HRNET_URL"
        echo "       Save it as: $HRNET_FILE"
    fi
fi

echo ""
echo "============================================="
echo "Download complete! Files in models directory:"
echo "============================================="
ls -lh "$MODELS_DIR"/*.onnx 2>/dev/null || echo "No .onnx files found."
echo ""
echo "Next step: Run ./convert_models.sh inside your Ubuntu VM"
echo "           to convert these to Qualcomm DLC format."

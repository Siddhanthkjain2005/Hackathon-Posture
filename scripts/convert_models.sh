#!/bin/bash
# convert_models.sh
# Converts ONNX formats to Qualcomm DLC format using QAIRT / SNPE converters.

set -e

echo "============================================="
echo "FitSense Rehab Coach - SNPE Model Converter"
echo "============================================="

if [ -z "$SNPE_ROOT" ]; then
    echo "ERROR: SNPE_ROOT environment variable is not set."
    echo "Please source your SNPE/QAIRT SDK setup script first."
    exit 1
fi

# Propagate current python interpreter's path to PYTHONPATH to ensure
# embedded Python inside the SNPE/QAIRT binaries can find virtualenv packages
export PYTHONPATH="$(python3 -c "import sys; print(':'.join([p for p in sys.path if p]))"):$PYTHONPATH"

# Check for necessary python modules to avoid converter segmentation faults
echo "Verifying Python environment dependencies..."
if ! python3 -c "import onnxruntime; import onnxsim" 2>/dev/null; then
    echo "ERROR: 'onnxruntime' and/or 'onnxsim' python modules are not installed."
    echo "Without these, symbolic shape inference and model simplification will fail,"
    echo "which causes snpe-onnx-to-dlc to crash with a segmentation fault on dynamic tensors."
    echo ""
    echo "Please install them by running this command in your python environment (e.g. qairt_env):"
    echo "    pip install onnxruntime onnxsim"
    exit 1
fi
echo "✅ Python environment is ready."
echo ""

# Resolve paths relative to this script's location
SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
MODEL_DIR="$SCRIPT_DIR/../models"
ASSETS_DIR="$SCRIPT_DIR/../app/src/main/assets"

mkdir -p "$MODEL_DIR"
mkdir -p "$ASSETS_DIR"

# Verify ONNX files exist before attempting conversion
if [ ! -f "$MODEL_DIR/yolonas_s.onnx" ]; then
    echo "ERROR: $MODEL_DIR/yolonas_s.onnx not found."
    echo "Run ./download_models.sh first."
    exit 1
fi
if [ ! -f "$MODEL_DIR/hrnet_w32.onnx" ]; then
    echo "ERROR: $MODEL_DIR/hrnet_w32.onnx not found."
    echo "Run ./download_models.sh first."
    exit 1
fi

echo "[1/2] Converting YoloNAS-S (Person Detector)..."
echo "       Input: $MODEL_DIR/yolonas_s.onnx"
echo "       Input tensor: 'onnx::Cast_0' shape [1,3,640,640]"
snpe-onnx-to-dlc \
    --input_network "$MODEL_DIR/yolonas_s.onnx" \
    --output_path "$ASSETS_DIR/yolonas_s.dlc" \
    --input_dim "onnx::Cast_0" 1,3,640,640 \
    --out_name "graph2_num_predictions" \
    --out_name "graph2_pred_boxes" \
    --out_name "graph2_pred_scores" \
    --out_name "graph2_pred_classes"
echo "       ✅ yolonas_s.dlc created"

echo ""
echo "[2/2] Converting DWPose (Pose Estimator)..."
echo "       Input: $MODEL_DIR/hrnet_w32.onnx"
echo "       Input tensor: 'input' shape [1,3,384,288]"
snpe-onnx-to-dlc \
    --input_network "$MODEL_DIR/hrnet_w32.onnx" \
    --output_path "$ASSETS_DIR/hrnet_w32.dlc" \
    --input_dim "input" 1,3,384,288 \
    --out_name "simcc_x" \
    --out_name "simcc_y"
echo "       ✅ hrnet_w32.dlc created"

echo ""
echo "============================================="
echo "Conversion completed successfully!"
echo "============================================="
ls -lh "$ASSETS_DIR"/*.dlc

#!/bin/bash
# quantize_models_docker.sh
# Performs INT8 calibration quantization inside an emulated x86_64 Docker container.

set -e

# Resolve paths relative to this script's location
SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
WORKSPACE_DIR="$(cd "$SCRIPT_DIR/../.." && pwd)"

echo "============================================="
echo "FitSense Rehab Coach - Docker Model Quantizer"
echo "============================================="

# Ensure Docker is running
if ! docker info >/dev/null 2>&1; then
    echo "ERROR: Docker is not running. Please start Docker Desktop on your Mac."
    exit 1
fi

echo "Spinning up emulated x86_64 container to quantize models..."

docker run --platform linux/amd64 --rm \
  -v "$WORKSPACE_DIR:/workspace" \
  -v "$WORKSPACE_DIR/qairt_extracted:/qairt" \
  -w "/workspace" \
  ubuntu:22.04 \
  bash -c "
    set -e
    echo '============================================='
    echo '1. Installing packages...'
    echo '============================================='
    apt-get update && apt-get install -y python3 python3-pip python3-venv libgomp1 libglib2.0-0 libc++1 libc++abi1
    
    echo '============================================='
    echo '2. Setting up environment...'
    echo '============================================='
    export QAIRT_ROOT=/qairt/qairt/2.47.0.260601
    export PATH=\$QAIRT_ROOT/bin/x86_64-linux-clang:\$PATH
    export LD_LIBRARY_PATH=\$QAIRT_ROOT/lib/x86_64-linux-clang:\$LD_LIBRARY_PATH
    export PYTHONPATH=\$QAIRT_ROOT/lib/python:\$PYTHONPATH
    
    echo '============================================='
    echo '3. Installing python packages...'
    echo '============================================='
    python3 -m pip install --upgrade pip
    python3 -m pip install onnx==1.16.1 onnxruntime==1.18.1 onnxsim==0.4.36 numpy==1.24.3 PyYAML
    
    # Propagate venv libraries path
    export PYTHONPATH=\"\$(python3 -c \"import sys; print(':'.join([p for p in sys.path if p]))\"): \$PYTHONPATH\"
    
    echo '============================================='
    echo '4. Quantizing YoloNAS-S...'
    echo '============================================='
    cd /workspace/FitSenseRehabCoach/app/src/main/assets
    snpe-dlc-quantize \
      --input_dlc yolonas_s.dlc \
      --input_list calibration_list_detector.txt \
      --output_dlc yolonas_s_quantized.dlc
      
    echo '============================================='
    echo '5. Quantizing DWPose...'
    echo '============================================='
    snpe-dlc-quantize \
      --input_dlc hrnet_w32.dlc \
      --input_list calibration_list_pose.txt \
      --output_dlc hrnet_w32_quantized.dlc
      
    echo '============================================='
    echo '6. Quantization completed successfully!'
    echo '============================================='
    ls -lh yolonas_s_quantized.dlc hrnet_w32_quantized.dlc
  "

#!/bin/bash
# convert_models_docker.sh
# Runs model conversion inside an emulated x86_64 Docker container.

set -e

# Resolve paths relative to this script's location
SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
WORKSPACE_DIR="$(cd "$SCRIPT_DIR/../.." && pwd)"

echo "============================================="
echo "FitSense Rehab Coach - Docker Model Converter"
echo "============================================="

# Ensure Docker is running
if ! docker info >/dev/null 2>&1; then
    echo "ERROR: Docker is not running. Please start Docker Desktop on your Mac."
    exit 1
fi

echo "Spinning up emulated x86_64 container to convert models..."

docker run --platform linux/amd64 --rm \
  -v "$WORKSPACE_DIR:/workspace" \
  -w "/workspace" \
  ubuntu:22.04 \
  bash -c "
    set -e
    echo '============================================='
    echo '1. Installing packages...'
    echo '============================================='
    apt-get update && apt-get install -y python3 python3-pip python3-venv unzip libgomp1 libglib2.0-0 libc++1 libc++abi1
    
    echo '============================================='
    echo '2. Unzipping QAIRT SDK...'
    echo '============================================='
    mkdir -p /qairt
    unzip -q /workspace/v2.47.0.260601.zip -d /qairt
    
    echo '============================================='
    echo '3. Setting up environment...'
    echo '============================================='
    export QAIRT_ROOT=/qairt/qairt/2.47.0.260601
    export PATH=\$QAIRT_ROOT/bin/x86_64-linux-clang:\$PATH
    export LD_LIBRARY_PATH=\$QAIRT_ROOT/lib/x86_64-linux-clang:\$LD_LIBRARY_PATH
    export PYTHONPATH=\$QAIRT_ROOT/lib/python:\$PYTHONPATH
    
    echo '============================================='
    echo '4. Installing python packages...'
    echo '============================================='
    python3 -m pip install --upgrade pip
    python3 -m pip install onnx==1.16.1 onnxruntime==1.18.1 onnxsim==0.4.36 numpy==1.24.3 PyYAML
    
    # Propagate venv libraries path
    export PYTHONPATH=\"\$(python3 -c \"import sys; print(':'.join([p for p in sys.path if p]))\"): \$PYTHONPATH\"
    
    echo '============================================='
    echo '5. Converting YoloNAS-S...'
    echo '============================================='
    snpe-onnx-to-dlc \
      --input_network /workspace/FitSenseRehabCoach/models/yolonas_s.onnx \
      --output_path /workspace/FitSenseRehabCoach/app/src/main/assets/yolonas_s.dlc \
      --input_dim \"onnx::Cast_0\" 1,3,640,640 \
      --out_name \"graph2_num_predictions\" \
      --out_name \"graph2_pred_boxes\" \
      --out_name \"graph2_pred_scores\" \
      --out_name \"graph2_pred_classes\"
      
    echo '============================================='
    echo '6. Converting DWPose...'
    echo '============================================='
    snpe-onnx-to-dlc \
      --input_network /workspace/FitSenseRehabCoach/models/hrnet_w32.onnx \
      --output_path /workspace/FitSenseRehabCoach/app/src/main/assets/hrnet_w32.dlc \
      --input_dim \"input\" 1,3,384,288 \
      --out_name \"simcc_x\" \
      --out_name \"simcc_y\"
      
    echo '============================================='
    echo '7. Conversion completed successfully!'
    echo '============================================='
    ls -lh /workspace/FitSenseRehabCoach/app/src/main/assets/*.dlc
  "

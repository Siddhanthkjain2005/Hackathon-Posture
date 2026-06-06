#!/usr/bin/env python3
# download_models.py
# Downloads and exports yolonas_s.onnx and hrnet_w32.onnx for conversion.

import os
import urllib.request
import sys
import subprocess

def download_with_user_agent(url, dest):
    """Downloads a file using a custom User-Agent to bypass Hugging Face / CDN blocks."""
    print(f"Downloading from: {url}")
    # Custom headers representing a standard browser request
    headers = {
        'User-Agent': 'Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36'
    }
    req = urllib.request.Request(url, headers=headers)
    try:
        with urllib.request.urlopen(req) as response, open(dest, 'wb') as out_file:
            meta = response.info()
            file_size = int(meta.get("Content-Length", 0))
            print(f"File Size: {file_size / (1024*1024):.2f} MB")
            
            block_size = 8192
            downloaded = 0
            while True:
                buffer = response.read(block_size)
                if not buffer:
                    break
                downloaded += len(buffer)
                out_file.write(buffer)
                if file_size > 0:
                    percent = int(downloaded * 100 / file_size)
                    sys.stdout.write(f"\rProgress: {percent}% ({downloaded / (1024*1024):.2f} MB)")
                    sys.stdout.flush()
            print("\nDownload complete.")
        return True
    except Exception as e:
        print(f"\nError downloading: {e}")
        return False

def main():
    print("=============================================")
    print("FitSense Rehab Coach - Model Downloader/Exporter")
    print("=============================================")

    scripts_dir = os.path.dirname(os.path.abspath(__file__))
    models_dir = os.path.join(scripts_dir, "../models")
    os.makedirs(models_dir, exist_ok=True)

    # 1. Download HRNetPose ONNX from Microsoft's public repository on Hugging Face (non-gated)
    print("\n[1/2] Fetching HRNetPose.onnx (from Microsoft DML Hub)...")
    hrnet_url = "https://huggingface.co/microsoft/dml-ai-hub-models/resolve/main/hrnet_pose/hrnet_pose.onnx"
    hrnet_dest = os.path.join(models_dir, "hrnet_w32.onnx")
    
    success = download_with_user_agent(hrnet_url, hrnet_dest)
    if not success:
        print("Please download it manually from https://huggingface.co/microsoft/dml-ai-hub-models/resolve/main/hrnet_pose/hrnet_pose.onnx and save it as 'models/hrnet_w32.onnx'")

    # 2. Export YoloNAS-S using super-gradients
    print("\n[2/2] Exporting YoloNAS-S to ONNX...")
    try:
        # Check if super-gradients is installed
        import super_gradients
    except ImportError:
        print("Installing super-gradients package to export the model (this may take a minute)...")
        try:
            subprocess.check_call([sys.executable, "-m", "pip", "install", "super-gradients"])
            import super_gradients
        except Exception as e:
            print("\nError installing super-gradients.")
            print("=========================================================================")
            print("IMPORTANT: This script was run on your macOS host which uses Python 3.12.")
            print("Since super-gradients relies on older packages like 'onnx' and 'protobuf',")
            print("pip tried to compile them from source, which failed because 'cmake' is missing.")
            print("")
            print("To resolve this, please do EITHER:")
            print("  Option A (Recommended): Run this script INSIDE your Ubuntu UTM VM.")
            print("     Since the VM uses Python 3.10, pre-built binary wheels are available")
            print("     and it will install instantly without compiling anything.")
            print("  Option B: Install cmake on your Mac first via Homebrew:")
            print("     brew install cmake")
            print("     And then re-run this script.")
            print("=========================================================================")
            sys.exit(1)

    from super_gradients.training import models
    from super_gradients.common.object_names import Models

    yolo_dest = os.path.join(models_dir, "yolonas_s.onnx")
    try:
        print("Loading YOLO-NAS-S weights and exporting...")
        model = models.get(Models.YOLO_NAS_S, pretrained_weights="coco")
        model.eval()
        # Prep model with input size matching our C++ preprocessor configuration (320x320)
        model.prep_model_for_conversion(input_size=[1, 3, 320, 320])
        model.export(yolo_dest, postprocessing=None, preprocessing=None)
        print(f"yolonas_s.onnx exported successfully to: {yolo_dest}")
    except Exception as e:
        print(f"Error exporting YoloNAS-S: {e}")

    print("\nModel preparation check complete!")
    print("Files in models directory:")
    for f in os.listdir(models_dir):
        path = os.path.join(models_dir, f)
        if os.path.isfile(path):
            print(f"  - {f} ({os.path.getsize(path) / (1024*1024):.2f} MB)")

if __name__ == "__main__":
    main()

#!/usr/bin/env python3
# prepare_calibration.py
# Generates representative .raw images and calibration lists for SNPE INT8 quantization.

import os
import numpy as np
import cv2

def main():
    print("=============================================")
    print("FitSense Rehab Coach - Calibration Generator")
    print("=============================================")

    # Directories
    scripts_dir = os.path.dirname(os.path.abspath(__file__))
    assets_dir = os.path.join(scripts_dir, "../app/src/main/assets")
    raw_out_dir = os.path.join(assets_dir, "calibration_raw")
    
    os.makedirs(raw_out_dir, exist_ok=True)

    # YoloNAS: 640x640, RGB, NCHW layout, values in [0.0, 1.0] (usually normalized)
    det_size = (640, 640)
    # DWPose: 384x288 (WxH), RGB, NCHW layout, values normalized using ImageNet mean/std
    pose_size = (288, 384)  # width=288, height=384

    num_samples = 10
    
    # We will write paths relative to the directory where snpe-dlc-quantize will be run
    det_list_path = os.path.join(assets_dir, "calibration_list_detector.txt")
    pose_list_path = os.path.join(assets_dir, "calibration_list_pose.txt")

    det_lines = []
    pose_lines = []

    print(f"Generating {num_samples} synthetic calibration images...")

    for i in range(num_samples):
        # Generate synthetic images (e.g. circles, lines, resembling a person standing)
        img = np.zeros((480, 640, 3), dtype=np.uint8)
        # Draw background pattern
        cv2.circle(img, (320, 240), 100, (128, 128, 128), -1)
        # Draw head
        cv2.circle(img, (320, 150), 30, (200, 200, 200), -1)
        # Draw torso/limbs
        cv2.line(img, (320, 180), (320, 300), (200, 200, 200), 10)
        cv2.line(img, (320, 200), (280, 250), (200, 200, 200), 8)
        cv2.line(img, (320, 200), (360, 250), (200, 200, 200), 8)
        cv2.line(img, (320, 300), (290, 380), (200, 200, 200), 8)
        cv2.line(img, (320, 300), (350, 380), (200, 200, 200), 8)

        # ── Preprocess for YoloNAS Detector (320x320) ──
        det_img = cv2.resize(img, det_size)
        det_img = cv2.cvtColor(det_img, cv2.COLOR_BGR2RGB)
        det_img = det_img.astype(np.float32) / 255.0  # Normalize to [0, 1]
        det_img = np.transpose(det_img, (2, 0, 1))    # HWC -> CHW
        det_raw_path = os.path.join(raw_out_dir, f"det_sample_{i}.raw")
        det_img.tofile(det_raw_path)
        
        # Add relative path from the app/src/main/assets directory
        det_lines.append(f"calibration_raw/det_sample_{i}.raw")

        # ── Preprocess for HRNet Pose (256x192) ──
        pose_img = cv2.resize(img, pose_size)
        pose_img = cv2.cvtColor(pose_img, cv2.COLOR_BGR2RGB)
        pose_img = pose_img.astype(np.float32) / 255.0
        
        # ImageNet normalization
        mean = np.array([0.485, 0.456, 0.406], dtype=np.float32)
        std = np.array([0.229, 0.224, 0.225], dtype=np.float32)
        pose_img = (pose_img - mean) / std
        
        pose_img = np.transpose(pose_img, (2, 0, 1))  # HWC -> CHW
        pose_raw_path = os.path.join(raw_out_dir, f"pose_sample_{i}.raw")
        pose_img.tofile(pose_raw_path)
        
        # Add relative path
        pose_lines.append(f"calibration_raw/pose_sample_{i}.raw")

    # Write list files
    with open(det_list_path, "w") as f:
        f.write("\n".join(det_lines) + "\n")
        
    with open(pose_list_path, "w") as f:
        f.write("\n".join(pose_lines) + "\n")

    print("Calibration preparation complete!")
    print(f"  -> Generated raw files in: {raw_out_dir}")
    print(f"  -> Created detector list: {det_list_path}")
    print(f"  -> Created pose list: {pose_list_path}")

if __name__ == "__main__":
    main()

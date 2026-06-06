# FitSense Rehab Coach

AI-powered real-time orthopedic rehabilitation assistant accelerated on Qualcomm RB3 Gen 2 (QCS6490) using the Hexagon HTP NPU.

---

## ⚡ Overview
FitSense Rehab Coach is an on-device Android application designed to guide patients through orthopedic physical therapy exercises. It tracks skeletal keypoints, calculates joint angles, counts repetitions via a state machine, computes a multi-dimensional rehabilitation quality score, and detects biomechanical injury risks in real time.

All machine learning inferences are executed offline on the **Qualcomm Hexagon NPU** for ultra-low latency (~15ms combined), zero cloud dependence, and complete patient privacy.

---

## 🏗️ Architecture & Tech Stack
- **OS Platform**: Android SDK 34 (Min SDK 26) targeting **Qualcomm RB3 Gen 2** (arm64-v8a)
- **User Interface**: Declarative Jetpack Compose UI with glassmorphic dark theme and Canvas-drawn real-time overlays
- **Database**: Room SQLite for offline-first local session tracking, rep records, and historical telemetry
- **Native Inference**: C++ NDK 25, linking against Qualcomm Neural Processing SDK (`libSNPE.so`) for Hexagon NPU offloading
- **AI Models**:
  1. **Person Detector**: YoloNAS-S (INT8 Quantized, 320x320)
  2. **Pose Estimator**: HRNet-W32 (INT8 Quantized, 256x192)

---

## 📁 Repository Structure
```
FitSenseRehabCoach/
├── app/
│   ├── src/
│   │   ├── cpp/                   # Native C++ SNPE inference wrapper and JNI bridge
│   │   ├── java/com/fitsense/...  # Kotlin logic (UI, Domain Analysis, Room Data layer)
│   │   └── assets/                # INT8 DLC models & config JSON
│   ├── build.gradle.kts
│   └── proguard-rules.pro
├── scripts/                       # Automation scripts for conversion, quantization, and profiling
├── build.gradle.kts
└── settings.gradle.kts
```

---

## 🚀 Getting Started

### 1. Prerequisites
- Android Studio Hedgehog or newer
- Android NDK (version 25.1.8937393 or compatible)
- CMake (version 3.22.1 or newer)
- Qualcomm Neural Processing SDK (SNPE) v2.x

### 2. Model Pipeline Setup
Ensure your models are converted to SNPE Deep Learning Container (DLC) formats and placed inside the assets directory:
```bash
cd scripts
# Convert ONNX models to DLC
./convert_models.sh
# Quantize models to NPU-friendly INT8
./quantize_models.sh
```

### 3. Build & Deploy
Deploy directly onto the Qualcomm RB3 Gen 2 development board or emulator:
```bash
./scripts/deploy.sh
```

---

## 🩺 Clinical Telemetry Features
1. **Multi-Dimensional Rehab Scoring**: Evaluates workouts based on Range of Motion (ROM), joint stability, movement smoothness, consistency, and symmetry.
2. **Bilateral Symmetry Analysis**: Compares left-side and right-side kinematics dynamically to flag unilateral compensations.
3. **Biomechanical Risk Telemetry**: Detects hazardous movements (e.g., knee valgus cave or excessive forward leans) and alerts the patient and physiotherapist instantly.
4. **On-Device Benchmarking**: Compares NPU vs GPU vs CPU latency to showcase Hexagon NPU performance.

#!/bin/bash
# deploy.sh
# Builds and installs the FitSense Rehab Coach application onto RB3 Gen 2 or any connected ARM64 android device.

set -e

echo "============================================="
echo "FitSense Rehab Coach - Deploy to Qualcomm QIDK"
echo "============================================="

echo "Building App package..."
./gradlew assembleDebug

echo "Installing APK onto connected device..."
adb install -r app/build/outputs/apk/debug/app-debug.apk

echo "Starting Application..."
adb shell am start -n com.fitsense.rehabcoach/com.fitsense.rehabcoach.ui.MainActivity

echo "Deploy finished! App is running."

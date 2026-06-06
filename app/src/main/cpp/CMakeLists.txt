cmake_minimum_required(VERSION 3.22.1)
project("fitsense_native" LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

# ==============================================================================
# SNPE Library Configuration
# ==============================================================================
set(SNPE_LIB_DIR ${CMAKE_SOURCE_DIR}/../jniLibs/${ANDROID_ABI})
set(SNPE_INCLUDE_DIR ${CMAKE_SOURCE_DIR}/include/snpe)

# Import SNPE shared library
add_library(SNPE SHARED IMPORTED)
set_target_properties(SNPE PROPERTIES
    IMPORTED_LOCATION ${SNPE_LIB_DIR}/libSNPE.so
    IMPORTED_NO_SONAME TRUE)

# Include SNPE headers
include_directories(${SNPE_INCLUDE_DIR})

# ==============================================================================
# FitSense Native Library
# ==============================================================================
add_library(fitsense_native SHARED
    inference_jni.cpp
    snpe_inference.cpp
    person_detector.cpp
    pose_estimator.cpp
    frame_preprocessor.cpp
    benchmark.cpp
    exercise_analyzer.cpp)

target_include_directories(fitsense_native PRIVATE
    ${CMAKE_SOURCE_DIR}
    ${SNPE_INCLUDE_DIR})

target_link_libraries(fitsense_native
    SNPE
    android
    log
    jnigraphics
    m)

# Compiler flags for performance
target_compile_options(fitsense_native PRIVATE
    -O2
    -ffast-math
    -fexceptions
    -Wall
    -Wextra)

/**
 * FitSense Rehab Coach — Project-Level Build Script
 *
 * Top-level build configuration shared across all sub-projects/modules.
 * Plugin versions are declared here with `apply false` so each module
 * can opt-in individually.
 */

plugins {
    id("com.android.application") version "8.2.0" apply false
    id("org.jetbrains.kotlin.android") version "1.9.22" apply false
    id("com.google.devtools.ksp") version "1.9.22-1.0.17" apply false
}

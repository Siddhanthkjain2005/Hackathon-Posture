/**
 * FitSense Rehab Coach — App Module Build Script
 *
 * Configures the main application module with:
 *   • Jetpack Compose UI framework
 *   • CameraX for real-time video capture
 *   • Room for local session persistence
 *   • SNPE/C++ native layer via CMake
 *   • Vico charting for progress visualisation
 *
 * Target: Qualcomm RB3 Gen 2 (arm64-v8a, NPU-accelerated)
 */

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("com.google.devtools.ksp")
}

android {
    namespace = "com.fitsense.rehabcoach"
    compileSdk = 34

    val ndkLibsExist = file("src/main/jniLibs/arm64-v8a/libSNPE.so").exists()

    defaultConfig {
        applicationId = "com.fitsense.rehabcoach"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "1.0-hackathon"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // Configure native compilation only if Qualcomm SDK libraries are present
        if (ndkLibsExist) {
            ndk {
                abiFilters += "arm64-v8a"
            }
            externalNativeBuild {
                cmake {
                    arguments(
                        "-DANDROID_STL=c++_shared",
                        "-DANDROID_ARM_NEON=TRUE"
                    )
                    cppFlags("-std=c++17", "-O2", "-fexceptions", "-frtti")
                }
            }
        }

        // Store the SNPE DSP runtime in assets
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    // Point to the native CMake build script only if Qualcomm SDK libraries are present
    if (ndkLibsExist) {
        externalNativeBuild {
            cmake {
                path = file("src/main/cpp/CMakeLists.txt")
                version = "3.22.1"
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("debug") // TODO: production signing
        }
        debug {
            isMinifyEnabled = false
            applicationIdSuffix = ".debug"
            isDebuggable = true
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.8"
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
        // Prevent stripping of SNPE native libs
        jniLibs {
            useLegacyPackaging = true
            keepDebugSymbols += "**/*.so"
        }
    }
}

dependencies {
    // ── Compose BOM — single source of truth for Compose versions ───────────
    val composeBom = platform("androidx.compose:compose-bom:2024.02.00")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    // ── Compose UI ──────────────────────────────────────────────────────────
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")

    // ── Activity & Navigation ───────────────────────────────────────────────
    implementation("androidx.activity:activity-compose:1.8.2")
    implementation("androidx.navigation:navigation-compose:2.7.7")

    // ── Lifecycle (ViewModel + Compose integration) ─────────────────────────
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.7.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.7.0")

    // ── CameraX — real-time pose estimation camera feed ─────────────────────
    implementation("androidx.camera:camera-core:1.3.1")
    implementation("androidx.camera:camera-camera2:1.3.1")
    implementation("androidx.camera:camera-lifecycle:1.3.1")
    implementation("androidx.camera:camera-view:1.3.1")

    // ── Room — local session & progress persistence ─────────────────────────
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")

    // ── DataStore Preferences — user settings ───────────────────────────────
    implementation("androidx.datastore:datastore-preferences:1.0.0")

    // ── Coroutines ──────────────────────────────────────────────────────────
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.7.3")

    // ── Vico Charts — progress visualisation ────────────────────────────────
    implementation("com.patrykandpatrick.vico:compose-m3:2.0.0-alpha.19")

    // ── Core KTX & Compatibility ────────────────────────────────────────────
    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.appcompat:appcompat:1.6.1")
    implementation("com.google.android.material:material:1.11.0")

    // ── Testing ─────────────────────────────────────────────────────────────
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.1.5")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.5.1")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")

    // ── ML Kit Pose Detection — fallback for non-Qualcomm devices ───────────
    implementation("com.google.mlkit:pose-detection:18.0.0-beta5")
    implementation("com.google.mlkit:pose-detection-accurate:18.0.0-beta5")
}

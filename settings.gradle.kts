/**
 * FitSense Rehab Coach — Settings
 *
 * Qualcomm-powered AI physiotherapy coach for RB3 Gen 2.
 * Configures plugin management and dependency resolution for all modules.
 */

pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "FitSenseRehabCoach"
include(":app")

pluginManagement {
    includeBuild("gradle/build-logic")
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

plugins {
    // Downloads a matching JDK when a toolchain (JDK 21) is not installed locally.
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.PREFER_PROJECT)
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

rootProject.name = "transmission"

// Library
include(":transmission")
include(":transmission-viewmodel")
include(":transmission-test")
include(":transmission-id-processor")

// Tooling
include(":transmission-visualizer")

// Sample: shared KMP code plus one entry point per platform (iOS lives in samples/shop/iosApp)
include(":samples:shop:shared")
include(":samples:shop:androidApp")
include(":samples:shop:desktopApp")

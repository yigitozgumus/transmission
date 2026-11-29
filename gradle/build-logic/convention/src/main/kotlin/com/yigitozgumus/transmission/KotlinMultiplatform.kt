package com.yigitozgumus.transmission

import com.android.build.api.dsl.KotlinMultiplatformAndroidLibraryTarget
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.plugins.ExtensionAware
import org.gradle.kotlin.dsl.configure
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension

/**
 * Kotlin Multiplatform library with Android (Android-KMP library plugin), JVM and iOS (arm64 device and simulator)
 * targets.
 *
 * The JVM target is named `desktop` when the Compose Multiplatform plugin is applied before this one, and `jvm`
 * otherwise. Each module sets its own Android namespace in `kotlin { android { namespace = "..." } }`.
 */
class KotlinMultiplatformConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("org.jetbrains.kotlin.multiplatform")
        pluginManager.apply("com.android.kotlin.multiplatform.library")

        extensions.configure<KotlinMultiplatformExtension> {
            jvmToolchain(Versions.JDK)

            (this as ExtensionAware).extensions.configure<KotlinMultiplatformAndroidLibraryTarget>("android") {
                compileSdk = Versions.COMPILE_SDK
                minSdk = Versions.MIN_SDK
                compilerOptions { jvmTarget.set(Versions.JVM_TARGET) }
            }

            if (pluginManager.hasPlugin("org.jetbrains.compose")) jvm("desktop") else jvm()

            // iosX64 (Intel simulators) is no longer published by the JetBrains libraries we depend on.
            iosArm64()
            iosSimulatorArm64()
        }
    }
}

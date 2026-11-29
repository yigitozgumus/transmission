import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget

plugins {
    // Applied before the KMP convention so the JVM target is named "desktop".
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
    id("com.yigitozgumus.transmission.kotlin.multiplatform")
}

kotlin {
    android {
        namespace = "com.yigitozgumus.transmission.shop.shared"
    }

    // iOS framework imported by iosApp as `Shop`
    targets.withType<KotlinNativeTarget>().configureEach {
        binaries.framework {
            baseName = "Shop"
            isStatic = true
        }
    }

    sourceSets {
        commonMain.dependencies {
            implementation(project(":transmission"))
            implementation(project(":transmission-viewmodel"))

            api(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.ui)
            implementation(libs.compose.material3)
            implementation(libs.compose.material.icons.extended)
            implementation(libs.jetbrains.lifecycle.viewmodel.compose)

            api(project.dependencies.platform(libs.koin.bom))
            api(libs.koin.core)
            implementation(libs.koin.compose)
            implementation(libs.koin.compose.viewmodel)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(project(":transmission-test"))
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}

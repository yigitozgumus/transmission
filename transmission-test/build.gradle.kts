plugins {
    id("com.yigitozgumus.transmission.kotlin.multiplatform")
    id("com.yigitozgumus.transmission.publish")
    id("com.yigitozgumus.transmission.dokka")
}

kotlin {
    android {
        namespace = "com.yigitozgumus.transmission.test"
    }
    sourceSets {
        // A test library: its test dependencies are part of its API.
        commonMain.dependencies {
            api(project(":transmission"))
            api(libs.kotlinx.coroutines.test)
            api(kotlin("test"))
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.turbine)
        }
    }
}

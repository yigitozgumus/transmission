plugins {
    id("com.yigitozgumus.transmission.android.library")
    id("com.yigitozgumus.transmission.kotlin.multiplatform")
    id("com.yigitozgumus.transmission.publish")
    id("com.yigitozgumus.transmission.dokka")
}

android {
    namespace = "com.yigitozgumus.transmission.viewmodel"
}

kotlin {
    sourceSets {
        applyDefaultHierarchyTemplate()
        commonMain.dependencies {
            api(project(":transmission"))
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.lifecycle.viewmodel.compose)
            implementation(libs.junit)
            implementation(kotlin("test"))
            implementation(libs.turbine)
        }
    }
}



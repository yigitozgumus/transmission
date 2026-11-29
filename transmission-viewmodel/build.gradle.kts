plugins {
    id("com.yigitozgumus.transmission.kotlin.multiplatform")
    id("com.yigitozgumus.transmission.publish")
    id("com.yigitozgumus.transmission.dokka")
}

kotlin {
    android {
        namespace = "com.yigitozgumus.transmission.viewmodel"
    }
    sourceSets {
        commonMain.dependencies {
            api(project(":transmission"))
            api(libs.jetbrains.lifecycle.viewmodel)
            implementation(libs.kotlinx.coroutines.core)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}

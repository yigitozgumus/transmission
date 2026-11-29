plugins {
    id("com.yigitozgumus.transmission.android.library")
    id("com.yigitozgumus.transmission.kotlin.multiplatform")
    id("com.yigitozgumus.transmission.publish")
    id("com.yigitozgumus.transmission.dokka")
}

android {
    namespace = "com.yigitozgumus.transmission.core"
}

kotlin {
    sourceSets {
        applyDefaultHierarchyTemplate()
        commonMain.dependencies {
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlin.stdlib)
        }
        commonTest.dependencies {
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.junit)

            implementation(kotlin("test"))
            implementation(libs.turbine)
        }
    }
}



// Benchmarks are opt-in: ./gradlew :transmission:jvmTest -Pbenchmark
tasks.withType<Test>().configureEach {
    if (project.hasProperty("benchmark")) {
        filter { includeTestsMatching("com.yigitozgumus.transmission.benchmark.*") }
        testLogging { showStandardStreams = true }
    } else {
        exclude("**/benchmark/**")
    }
}

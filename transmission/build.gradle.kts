plugins {
    id("com.yigitozgumus.transmission.kotlin.multiplatform")
    id("com.yigitozgumus.transmission.publish")
    id("com.yigitozgumus.transmission.dokka")
}

kotlin {
    android {
        namespace = "com.yigitozgumus.transmission.core"
    }
    sourceSets {
        commonMain.dependencies {
            implementation(libs.kotlinx.coroutines.core)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.test)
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

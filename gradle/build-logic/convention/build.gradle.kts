import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

plugins {
    `kotlin-dsl`
}

repositories {
    mavenCentral()
    google()
    gradlePluginPortal()
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
}

// Gradle's embedded Kotlin is older than the Kotlin Gradle plugin we compile against.
tasks.withType<KotlinCompile>().configureEach {
    compilerOptions.freeCompilerArgs.add("-Xskip-metadata-version-check")
}

gradlePlugin {
    plugins {
        register("kotlinMultiplatform") {
            id = "com.yigitozgumus.transmission.kotlin.multiplatform"
            implementationClass = "com.yigitozgumus.transmission.KotlinMultiplatformConventionPlugin"
        }
        register("androidApplication") {
            id = "com.yigitozgumus.transmission.android.application"
            implementationClass = "com.yigitozgumus.transmission.AndroidApplicationConventionPlugin"
        }
        register("publishConvention") {
            id = "com.yigitozgumus.transmission.publish"
            implementationClass = "com.yigitozgumus.transmission.PublishConvention"
        }
        register("dokka") {
            id = "com.yigitozgumus.transmission.dokka"
            implementationClass = "com.yigitozgumus.transmission.DokkaConventionPlugin"
        }
    }
}

dependencies {
    compileOnly(libs.android.gradle.plugin)
    compileOnly(libs.kotlin.gradle.plugin)
    compileOnly(libs.dokka.gradle.plugin)
    compileOnly(libs.maven.publish.gradle.plugin)
}

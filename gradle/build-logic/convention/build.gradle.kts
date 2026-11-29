plugins {
    `kotlin-dsl`
}

repositories {
    mavenCentral()
    google()
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(17)
    }
}

gradlePlugin {
    plugins {
        register("publishConvention") {
            id = "com.yigitozgumus.transmission.publish"
            implementationClass = "com.yigitozgumus.transmission.PublishConvention"
        }
        register("androidLibrary") {
            id = "com.yigitozgumus.transmission.android.library"
            implementationClass = "com.yigitozgumus.transmission.AndroidLibraryConventionPlugin"
        }
        register("androidApplication") {
            id = "com.yigitozgumus.transmission.android.application"
            implementationClass = "com.yigitozgumus.transmission.AndroidApplicationConventionPlugin"
        }
        register("kotlinMultiplatform") {
            id = "com.yigitozgumus.transmission.kotlin.multiplatform"
            implementationClass = "com.yigitozgumus.transmission.KotlinMultiplatformConventionPlugin"
        }
        register("dokka") {
            id = "com.yigitozgumus.transmission.dokka"
            implementationClass = "com.yigitozgumus.transmission.DokkaConventionPlugin"
        }
        register("detekt") {
            id = "com.yigitozgumus.transmission.detekt"
            implementationClass = "com.yigitozgumus.transmission.DetektConventionPlugin"
        }
    }
}

dependencies {
    implementation(libs.gradle.maven.publish.plugin)
    compileOnly(libs.android.gradlePlugin)
    compileOnly(libs.kotlin.gradlePlugin)
    compileOnly(libs.dokka.gradlePlugin)
}
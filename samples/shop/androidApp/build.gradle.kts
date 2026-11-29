plugins {
    id("com.yigitozgumus.transmission.android.application")
    alias(libs.plugins.compose.compiler)
}

android {
    namespace = "com.yigitozgumus.transmission.shop"
    defaultConfig {
        applicationId = "com.yigitozgumus.transmission.shop"
        versionCode = 1
        versionName = "1.0"
    }
}

dependencies {
    implementation(project(":samples:shop:shared"))
    implementation(libs.androidx.activity.compose)
    implementation(project.dependencies.platform(libs.koin.bom))
    implementation(libs.koin.android)
}

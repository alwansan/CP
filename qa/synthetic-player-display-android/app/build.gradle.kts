plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.alwansan.cp.syntheticplayerdisplay"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.alwansan.cp.syntheticplayerdisplay"
        minSdk = 24
        targetSdk = 32
        versionCode = 1
        versionName = "0.1-fixture"
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
// Platform Views and platform Instrumentation only. No AndroidX, player, data or network dependency.

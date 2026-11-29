plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.focuslock.xplus"
    compileSdk = 34
    defaultConfig {
        applicationId = "com.focuslock.xplus"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "12.0"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildTypes { release { isMinifyEnabled = false } }
}

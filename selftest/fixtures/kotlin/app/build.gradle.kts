plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.lifeos.selftest.kotlin"
    compileSdk = 34
    defaultConfig {
        applicationId = "com.lifeos.selftest.kotlin"
        minSdk = 24
        targetSdk = 34
        versionCode = 3
        versionName = "1.0"
    }
    buildTypes { release { isMinifyEnabled = false } }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}

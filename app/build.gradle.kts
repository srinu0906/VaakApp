plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.vaak.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.vaak.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    // Navigation between Home, Learn/Practice, and Settings
    implementation("androidx.navigation:navigation-compose:2.8.5")

    // Encrypted local storage for Gemini API key & user profile
    implementation("androidx.security:security-crypto:1.1.0-alpha06")

    // Coroutines for background audio & WebSocket work
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    // OkHttp for Gemini Live WebSocket streaming
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
}
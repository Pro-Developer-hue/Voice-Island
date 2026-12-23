plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val build = System.getenv("GITHUB_RUN_NUMBER")?.toInt() ?: 1

android {
    namespace = "io.github.prodeveloperhue.voiceisland"
    compileSdk = 35

    defaultConfig {
        applicationId = "io.github.prodeveloperhue.voiceisland"
        minSdk = 26
        targetSdk = 35
        versionCode = build
        versionName = "0.1.$build"
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    packaging { jniLibs { useLegacyPackaging = true } } // compressed, smaller download
}

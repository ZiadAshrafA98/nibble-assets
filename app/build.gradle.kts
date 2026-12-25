plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.nibble.pet"
    compileSdk = 34
    defaultConfig {
        applicationId = "com.nibble.pet"
        minSdk = 26
        targetSdk = 34
        versionCode = 10
        versionName = "2.1"
    }
    // One fixed debug key, so each new build installs over the last one.
    signingConfigs {
        getByName("debug") {
            storeFile = file("nibble-debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    lint { abortOnError = false }
}

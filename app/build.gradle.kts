plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "app.moebelapp"
    compileSdk { version = release(37) { minorApiLevel = 2 } }

    defaultConfig {
        // Nach der ersten Veröffentlichung im Play Store lässt sich diese Kennung nicht mehr ändern.
        applicationId = "app.moebelapp"
        minSdk = 29
        targetSdk = 36
        versionCode = 6
        versionName = "0.6.0"
        // Handys ab Android 10 rechnen mit arm64. Nur der Emulator im automatischen Test braucht x86_64.
        ndk { abiFilters += if (providers.gradleProperty("emulator").isPresent) "x86_64" else "arm64-v8a" }
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        // Fester Schlüssel nur für Testfassungen, damit sich neue Fassungen über alte installieren lassen.
        // Der Play-Store-Schlüssel gehört niemals ins Repository.
        getByName("debug") {
            storeFile = rootProject.file("signatur/test.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".test"
            versionNameSuffix = "-test"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    buildFeatures { compose = true }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.androidx.core)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.webkit)
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.opencv)
    implementation(libs.onnxruntime)
    testImplementation(libs.junit)
    testImplementation(libs.json)
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test)
    androidTestImplementation(libs.androidx.test.ext)
    debugImplementation(libs.compose.ui.test.manifest)
}

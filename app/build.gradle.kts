import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Release signing: put keystore.properties (storeFile, storePassword, keyAlias, keyPassword) in the
// project root to sign with your own key. Without it the release build falls back to the debug key,
// so it still installs and can be shared for testing (use a real keystore for a store release).
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
val hasReleaseKeystore = keystoreProps.getProperty("storeFile") != null

android {
    namespace = "com.studentos.launcher"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.studentos.launcher"
        minSdk = 26            // java.time + adaptive icons without desugaring
        targetSdk = 35
        // Shown in Settings > About (read from BuildConfig.VERSION_NAME). Bump by 0.1 on every update: 1.5 -> 1.6 -> ...
        versionCode = 10
        versionName = "1.9"
        resourceConfigurations += listOf("en", "ar")
    }

    // ---- Editions -----------------------------------------------------------------
    // One dimension, one flavor for now. To add an edition later:
    //   1. add `create("university") { ... }` below,
    //   2. add app/src/university/ (res/values/strings.xml with app_name, extra code),
    //   3. gate edition-only features through BuildConfig.EDITION or flavor source sets.
    flavorDimensions += "edition"
    productFlavors {
        create("student") {
            dimension = "edition"
            applicationIdSuffix = ".student"
            versionNameSuffix = "-student"
            buildConfigField("String", "EDITION", "\"student\"")
            buildConfigField("Boolean", "SHOWS_ADS", "false")
        }
        // Private edition: same launcher + the Casio fx-991ES PLUS emulator window (src/studentCalc).
        // Different applicationId, so it installs next to the public `student` build.
        create("studentCalc") {
            dimension = "edition"
            applicationIdSuffix = ".calc"
            versionNameSuffix = "-calc"
            buildConfigField("String", "EDITION", "\"studentCalc\"")
            buildConfigField("Boolean", "SHOWS_ADS", "false")
        }
        // create("university") { dimension = "edition"; applicationIdSuffix = ".university"; ... }
        // create("work")       { dimension = "edition"; applicationIdSuffix = ".work"; ... }
    }

    signingConfigs {
        if (hasReleaseKeystore) {
            create("release") {
                storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            signingConfig = if (hasReleaseKeystore) signingConfigs.getByName("release") else signingConfigs.getByName("debug")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.09.03")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")

    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")

    // Only the Calc edition serves the emulator through WebViewAssetLoader; `student` does not get this library.

    debugImplementation("androidx.compose.ui:ui-tooling")
}

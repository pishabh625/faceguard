import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.faceguard"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.faceguard"
        minSdk = 29
        targetSdk = 35
        versionCode = 2
        versionName = "0.2.0"
        // English only: drops the string tables of every library locale.
        androidResources { localeFilters += "en" }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlinOptions { jvmTarget = "11" }

    // One small APK per ABI plus a universal one; phones install the matching split.
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a")
            isUniversalApk = true
        }
    }

    // Release key lives outside the repo (~/.faceguard); without it the release falls back to the debug key.
    val ks = Properties().apply {
        file("${System.getProperty("user.home")}/.faceguard/keystore.properties").takeIf { it.exists() }?.reader()?.use { load(it) }
    }
    signingConfigs {
        if (ks.isNotEmpty()) create("release") {
            storeFile = file(ks.getProperty("storeFile")); storePassword = ks.getProperty("storePassword")
            keyAlias = ks.getProperty("keyAlias"); keyPassword = ks.getProperty("keyPassword")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }
    packaging { resources.excludes += listOf("/META-INF/*.version", "/META-INF/{AL2.0,LGPL2.1}", "DebugProbesKt.bin", "kotlin-tooling-metadata.json") }
    buildFeatures { compose = true }

    // The model is memory-mapped straight from the APK, so it must stay uncompressed.
    androidResources { noCompress += "tflite" }
}

dependencies {
    // Same Compose / Material 3 Expressive versions the main ProParent app builds with.
    val compose = "1.8.3"
    implementation("androidx.activity:activity-compose:1.9.0")
    implementation("androidx.compose.ui:ui:$compose")
    implementation("androidx.compose.ui:ui-graphics:$compose")
    implementation("androidx.compose.foundation:foundation:$compose")
    implementation("androidx.compose.animation:animation:$compose")
    implementation("androidx.compose.material3:material3:1.4.0-alpha18")
    implementation("androidx.compose.material:material-icons-core:1.7.8")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.2")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.2")

    implementation("androidx.camera:camera-core:1.3.1")
    implementation("androidx.camera:camera-camera2:1.3.1")
    implementation("androidx.camera:camera-lifecycle:1.3.1")
    implementation("com.google.mlkit:face-detection:16.1.6")
    implementation("org.tensorflow:tensorflow-lite:2.14.0")

    testImplementation("junit:junit:4.13.2")
}

// Modified by andreds; see CHANGELOG.md.
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    // The package of the code. It keeps the name of the project this one is based on.
    namespace = "io.github.serifdrms.heyclaude"
    compileSdk = 37

    defaultConfig {
        applicationId = "io.github.theandreds.ehila"
        minSdk = 29
        targetSdk = 36
        versionCode = 13
        versionName = "0.9.0"

        // Real phones only; keeps the APK small.
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }
    }

    buildTypes {
        debug {
            // "Ehilà Test": an app of its own, installed next to the real one. Its name and its
            // icon are in src/debug.
            applicationIdSuffix = ".test"
            versionNameSuffix = "-test"
            // Debuggable builds run Compose animations noticeably slower. Turn this back on to
            // attach the debugger.
            isDebuggable = false
        }
        release {
            // The fastest variant and the one to use every day. It borrows the debug key so that
            // anyone can build and install it, GitHub included. The published app is signed by hand
            // in Android Studio with a key that is not in this repository; see CONTRIBUTING.md.
            signingConfig = signingConfigs.getByName("debug")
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

    // For tests that open a screen.
    testOptions { unitTests { isIncludeAndroidResources = true } }

    buildFeatures {
        compose = true
        aidl = true
        buildConfig = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.zxing.core)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.onnxruntime.android)
    implementation(libs.shizuku.api)
    implementation(libs.shizuku.provider)

    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
    // Android itself, for tests of what is saved on the phone.
    testImplementation(libs.robolectric)
}

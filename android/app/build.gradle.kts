plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
}

android {
    namespace = "com.sabri.recipes"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.sabri.recipes"
        minSdk = 31
        targetSdk = 35
        versionCode = 11
        versionName = "0.7.2"
    }

    // Release signing comes from environment variables (GitHub Actions secrets, see docs/SETUP.md).
    // Without them the release APK is signed with the debug key, which is fine for local testing.
    val releaseKeystore = System.getenv("RELEASE_KEYSTORE_PATH")?.let(::file)?.takeIf { it.exists() }
    signingConfigs {
        if (releaseKeystore != null) {
            create("release") {
                storeFile = releaseKeystore
                storePassword = System.getenv("RELEASE_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("RELEASE_KEY_ALIAS")
                keyPassword = System.getenv("RELEASE_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
            // yt-dlp ships a native Python per ABI; release targets modern phones only to keep the APK small.
            ndk { abiFilters += "arm64-v8a" }
        }
        debug {
            // x86_64 so the debug build also runs in the Android emulator.
            ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
        }
    }
    packaging {
        // youtubedl-android runs Python from the extracted native libs (README: extractNativeLibs="true").
        jniLibs { useLegacyPackaging = true }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }
    testOptions {
        // android.util.Log etc. return defaults in JVM unit tests instead of throwing.
        unitTests.isReturnDefaultValues = true
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.navigation:navigation-compose:2.8.5")
    implementation("androidx.work:work-runtime-ktx:2.9.1")

    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")

    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    implementation("io.coil-kt:coil-compose:2.7.0")
    // Background blur for the glass bar on Home. 1.2.2 is built on Compose 1.7.6, the same as the BOM above.
    implementation("dev.chrisbanes.haze:haze:1.2.2")

    // yt-dlp + Python for Android (GPL-3.0). No ffmpeg / aria2c artifacts on purpose (see docs/archive/ON_DEVICE_PLAN.md).
    implementation("io.github.junkfood02.youtubedl-android:library:0.18.1")

    testImplementation("junit:junit:4.13.2")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.8.1")
}

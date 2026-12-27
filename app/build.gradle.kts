plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

// The APK file name starts with this: Elnor-debug.apk, Elnor-release.apk (instead of app-debug.apk)
base {
    archivesName.set("Elnor")
}

android {
    namespace = "com.elnor.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.elnor.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        // One fixed debug key, kept in the repository (app/debug.keystore). Without it every CI
        // build creates a new random key, and Android refuses to install a new APK over the app
        // that is already on the phone ("App not installed ... conflicts with an existing
        // package"). This key is public on purpose: it is only for debug builds, never for a
        // release on Google Play.
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }

        // The release key is NOT in the repository (it is secret). CI gives it through the
        // environment: ELNOR_KEYSTORE_FILE, ELNOR_KEYSTORE_PASSWORD, ELNOR_KEY_ALIAS and
        // ELNOR_KEY_PASSWORD. Without them the release build is simply not signed.
        val releaseKeystoreFile = System.getenv("ELNOR_KEYSTORE_FILE")
        if (!releaseKeystoreFile.isNullOrBlank()) {
            create("release") {
                storeFile = file(releaseKeystoreFile)
                storePassword = System.getenv("ELNOR_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("ELNOR_KEY_ALIAS")
                keyPassword = System.getenv("ELNOR_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfigs.findByName("release")?.let { signingConfig = it }
            // SQLCipher has a native library for every processor type. Phones use these two; x86 is
            // only for emulators (the debug build keeps all of them), so the release APK stays smaller.
            ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
        }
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
        buildConfig = true // BuildConfig.VERSION_NAME: the version shown in Settings comes from versionName above
    }

    testOptions {
        unitTests {
            // Android classes that are not available in local tests (like Log) return defaults
            isReturnDefaultValues = true
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2026.06.00")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-savedstate:2.8.7") // SavedStateHandle of the editor
    // App lock: the phone's own fingerprint / face / screen-lock dialog (BiometricPrompt)
    implementation("androidx.biometric:biometric:1.1.0")
    implementation("androidx.fragment:fragment:1.8.5") // FragmentActivity, used by MainActivity

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    // 1.5.0-alpha23 on purpose (newer than the one in the BOM): it has the Material 3 Expressive
    // parts (button groups, floating toolbar, FAB menu, wavy progress, loading indicator ...).
    // The final 1.5.0 needs Compose 1.12, which needs Android Gradle plugin 9.1 and compileSdk 37;
    // alpha23 (July 2026) is the last one that still builds with this project's tools. Move to
    // 1.5.0 together with an update of the Android Gradle plugin and compileSdk.
    implementation("androidx.compose.material3:material3:1.5.0-alpha23")
    implementation("androidx.compose.material:material-icons-core")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")

    // Encrypts the notes database (see DatabaseEncryption.kt). @aar: the library has no dependencies
    // of its own to resolve, androidx.sqlite is the one Room already uses.
    implementation("net.zetetic:sqlcipher-android:4.13.0@aar")
    implementation("androidx.sqlite:sqlite:2.7.0")

    testImplementation("junit:junit:4.13.2")
    // Real org.json for local tests (the one inside android.jar only has empty stubs there)
    testImplementation("org.json:json:20260719")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")

    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test:core:1.6.1")
    androidTestImplementation("androidx.sqlite:sqlite-framework:2.4.0")
}

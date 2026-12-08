import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("io.github.takahirom.roborazzi")
}

android {
    namespace = "com.gostupid.launcher"
    compileSdk = 35

    defaultConfig {
        minSdk = 31
        targetSdk = 35
        versionCode = 49
        versionName = "0.40.1"
        // The Nothing Phone (1) is arm64; skipping other ABIs keeps MapLibre's native code small.
        ndk { abiFilters += "arm64-v8a" }
    }

    // Each app has its own fixed key, kept out of the repo (app/signing/ is ignored). The OS key is the
    // platform key GoStupidOS was built with, so `adb install -r` keeps updating the system app and the
    // SHA-1 registered with Spotify stays valid. The launcher's key is only ever the launcher's.
    // Without the files a build falls back to this machine's debug key: fine for tests, not for a phone
    // that already has the app, which will refuse an update signed by a different key.
    signingConfigs {
        getByName("debug") {
            val shared = file("signing/gostupid-debug.keystore")
            if (shared.exists()) {
                storeFile = shared
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
            }
        }
        create("launcher") {
            val store = file("signing/gostupid-launcher.keystore")
            val secrets = file("signing/gostupid-launcher.properties")
            if (store.exists() && secrets.exists()) {
                val p = Properties().apply { secrets.inputStream().use { load(it) } }
                storeFile = store
                storePassword = p.getProperty("storePassword")
                keyAlias = p.getProperty("keyAlias")
                keyPassword = p.getProperty("keyPassword")
            }
        }
    }

    // One codebase, two apps. Shared code is in src/main; what only one of them is lives in src/os or
    // src/launcher (its manifest, and Product.kt: its home words, its permissions, what it hands off).
    flavorDimensions += "product"
    productFlavors {
        // GoStupidOS: the whole phone. A privileged system app on the OS build in os/.
        create("os") {
            dimension = "product"
            applicationId = "com.gostupid.launcher"
            signingConfig = signingConfigs.getByName("debug")
        }
        // GoStupid Launcher: a home screen over another phone's own apps. An ordinary app.
        create("launcher") {
            dimension = "product"
            applicationId = "com.gostupid.home"
            // Google's map needs its key in the manifest when the app is built. The key is the user's own,
            // locked to this app's name and signature, and lives in app/signing (ignored), never in the repo.
            // Without the file the launcher builds with no Google key and uses the same map as the OS.
            manifestPlaceholders["googleMapsKey"] = file("signing/google-maps.properties").takeIf { it.exists() }
                ?.let { f -> Properties().apply { f.inputStream().use { load(it) } }.getProperty("key") }.orEmpty()
            signingConfig = signingConfigs.getByName("launcher").takeIf { it.storeFile != null } ?: signingConfigs.getByName("debug")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            it.systemProperty("robolectric.dependency.repo.url", "https://maven-central.storage-download.googleapis.com/maven2/")
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.01.01")
    implementation(composeBom)
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-util")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("org.maplibre.gl:android-sdk:13.8.0")
    // Google's map, for the launcher only: GoStupidOS has no Google services to run it on.
    "launcherImplementation"("com.google.android.gms:play-services-maps:19.2.0")
    implementation("androidx.camera:camera-camera2:1.4.2")
    implementation("androidx.camera:camera-lifecycle:1.4.2")
    implementation("androidx.camera:camera-view:1.4.2")
    // Spotify App Remote (Apache 2.0, from github.com/spotify/android-sdk) drives playback in the Spotify app.
    implementation(files("libs/spotify-app-remote-release-0.8.0.aar"))
    implementation("com.google.code.gson:gson:2.10.1")
    // System-only Android classes (the trust agent), needed to compile but supplied by the phone.
    compileOnly(project(":stubs"))

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.32.2")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.32.2")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}

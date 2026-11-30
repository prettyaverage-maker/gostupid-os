---
last_mapped_commit: 4869218ef6dec8638bc42a8cd767ad688908b53b
last_mapped_at: 2026-11-30
---
<!-- refreshed: 2026-11-30 -->
# Technology Stack

**Analysis Date:** 2026-11-30

## Languages

**Primary:**
- **Kotlin 2.2.10** - All application logic (`app/src/main/java/com/gostupid/launcher/**/*.kt`)
- **Gradle Kotlin DSL** - Build configuration (`build.gradle.kts`, `app/build.gradle.kts`, `settings.gradle.kts`)

**Secondary:**
- **Java 17** - JVM target compatibility (`compileOptions.sourceCompatibility = JavaVersion.VERSION_17` in `app/build.gradle.kts:42-45`)

## Runtime

**Environment:**
- **Android 14 (API 34)** - `targetSdk = 35` (Android 15 preview), `minSdk = 31` (Android 12) in `app/build.gradle.kts:10-15`
- **ART (Android Runtime)** - Native execution on device

**Package Manager:**
- **Gradle 8.7.3** - Android Gradle Plugin (`build.gradle.kts:2`)
- **Lockfile:** Not used (Gradle uses dynamic resolution via `repositories` in `settings.gradle.kts:8-14`)

## Frameworks

**Core:**
- **Jetpack Compose (Material 3)** - Declarative UI toolkit (`app/build.gradle.kts:46-70`)
  - Compose BOM: `2024.12.01` (`app/build.gradle.kts:64`)
  - `androidx.compose.material3:material3`
  - `androidx.compose.foundation:foundation`
  - `androidx.compose.ui:ui`
  - `androidx.activity:activity-compose:1.9.3`
  - `androidx.lifecycle:lifecycle-runtime-compose:2.8.7`
- **MapLibre GL Android SDK 13.8.0** - Vector map rendering (`app/build.gradle.kts:72`)
  - Custom style: `app/src/main/assets/map/gostupid-dark.json`
  - Tile source: OpenFreeMap (`https://tiles.openfreemap.org/planet`)
- **AndroidX Camera (CameraX) 1.4.2** - Camera functionality (`app/build.gradle.kts:73-75`)
  - `camera-camera2`, `camera-lifecycle`, `camera-view`
- **Spotify App Remote 0.8.0** - Local Spotify playback control (`app/build.gradle.kts:77`, local AAR at `app/libs/spotify-app-remote-release-0.8.0.aar`)

**Testing:**
- **JUnit 4.13.2** - Unit testing framework (`app/build.gradle.kts:80`)
- **Robolectric 4.14.1** - Android unit tests on JVM (`app/build.gradle.kts:81`)
- **Roborazzi 1.32.2** - Screenshot testing for Compose (`app/build.gradle.kts:82-83`)
  - `roborazzi-compose:1.32.2`
- **Compose UI Test JUnit4** - Compose-specific testing (`app/build.gradle.kts:84`)

**Build/Dev:**
- **Kotlin Compose Compiler Plugin 2.2.10** (`build.gradle.kts:4`)
- **Kotlin Android Plugin 2.2.10** (`build.gradle.kts:3`)
- **Android Gradle Plugin 8.7.3** (`build.gradle.kts:2`)

## Key Dependencies

**Critical:**
| Package | Version | Purpose |
|---------|---------|---------|
| `androidx.compose:compose-bom` | 2024.12.01 | Version alignment for all Compose libraries |
| `org.maplibre.gl:android-sdk` | 13.8.0 | Vector map rendering (MapLibre) |
| `androidx.camera:camera-*` | 1.4.2 | CameraX for camera features |
| `com.google.code.gson:gson` | 2.10.1 | JSON parsing (used in `Here.kt`, `Spotify.kt`) |
| `spotify-app-remote` | 0.8.0 (local AAR) | Spotify playback control via Spotify app |

**Infrastructure:**
| Package | Version | Purpose |
|---------|---------|---------|
| `org.robolectric:robolectric` | 4.14.1 | Android environment simulation for tests |
| `io.github.takahirom.roborazzi:roborazzi` | 1.32.2 | Visual regression / screenshot testing |
| `kotlinx.coroutines` | (transitive) | Async/await via suspend functions (used throughout) |

## Configuration

**Environment:**
- **Gradle JVM args:** `-Xmx4g -Dfile.encoding=UTF-8` (`gradle.properties:1`)
- **AndroidX enabled:** `android.useAndroidX=true` (`gradle.properties:2`)
- **Kotlin code style:** `official` (`gradle.properties:3`)
- **Non-transitive R class:** `android.nonTransitiveRClass=true` (`gradle.properties:4`)

**Build:**
- **Signing:** Debug keystore at `app/signing/gostupid-debug.keystore` (fallback to machine debug key) (`app/build.gradle.kts:24-34`)
- **NDK ABI filter:** `arm64-v8a` only (targeting Nothing Phone 1) (`app/build.gradle.kts:19`)
- **Minify:** Disabled for release (`isMinifyEnabled = false`, `app/build.gradle.kts:38`)
- **Compose enabled:** `buildFeatures { compose = true }` (`app/build.gradle.kts:47-48`)

**Repositories:**
```kotlin
// settings.gradle.kts:8-14
google()
maven("https://maven-central.storage-download.googleapis.com/maven2/")
mavenCentral()
```

## Platform Requirements

**Development:**
- **JDK 17+** (for Gradle/Kotlin compilation)
- **Android SDK** with API 35 (compile), API 31+ (min)
- **Gradle 8.7+** (wrapper included)
- **ADB** for device deployment

**Production (Device):**
- **Target device:** Nothing Phone (1) — `arm64-v8a` architecture
- **OS:** GoStupidOS (LineageOS 24.0 derivative) — app runs as **privileged system app** with device owner rights
- **Permissions:** Extensive system permissions (see `AndroidManifest.xml:4-44`)
  - `WRITE_SECURE_SETTINGS`, `NETWORK_AIRPLANE_MODE`, `MODIFY_PHONE_STATE` — only granted on GoStupidOS
  - Device admin receiver for lock screen enforcement
  - Default Home, Dialer, SMS apps

---

*Stack analysis: 2026-11-30*

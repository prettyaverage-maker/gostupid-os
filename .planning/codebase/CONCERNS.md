---
last_mapped_commit: 4869218ef6dec8638bc42a8cd767ad688908b53b
last_mapped_at: 2026-11-30
---
<!-- refreshed: 2026-11-30 -->
# Codebase Concerns

**Analysis Date:** 2026-11-30

## Tech Debt

**Global Mutable State (LockState, SpotifyPlayer, Router):**
- Issue: Multiple `object` singletons hold mutable state across the app (`LockState`, `SpotifyPlayer`, `Router`, `MarketsStore`). This creates implicit coupling, makes testing difficult, and risks stale state on process death/restart.
- Files: `app/src/main/java/com/gostupid/launcher/lock/LockData.kt`, `app/src/main/java/com/gostupid/launcher/music/Player.kt`, `app/src/main/java/com/gostupid/launcher/ui/Router.kt`
- Impact: Hard to isolate in tests; state doesn't survive process death; race conditions possible between UI and background updates.
- Fix approach: Migrate to `ViewModel` + `StateFlow`/`SharedFlow` with proper lifecycle awareness. Use Hilt/Koin for dependency injection.

**Direct SharedPreferences Usage in Composables:**
- Issue: `NotesScreen` reads/writes `SharedPreferences` directly in composition. `SettingsScreen` creates `Wifi`/`Bluetooth` objects in composition. This violates separation of concerns and makes testing impossible.
- Files: `app/src/main/java/com/gostupid/launcher/Notes.kt:22-31`, `app/src/main/java/com/gostupid/launcher/Settings.kt:41-44`
- Impact: Cannot unit test UI logic; preferences tied to composition lifecycle; no reactive updates when prefs change externally.
- Fix approach: Extract to `Repository` classes exposing `StateFlow`; inject into composables.

**No Dependency Injection Framework:**
- Issue: All dependencies instantiated manually (`remember { Wifi(context) }`, `remember { MarketsStore(context) }`, etc.). No inversion of control.
- Files: Throughout `Settings.kt`, `LockScreen.kt`, `MainActivity.kt`
- Impact: Impossible to swap implementations for testing; tight coupling to Android `Context`; boilerplate repetition.
- Fix approach: Adopt Hilt or Koin. Define modules for system services, repositories, API clients.

**WeatherSource Tightly Coupled to Open-Meteo:**
- Issue: `WeatherSource.current()` hardcodes Open-Meteo API URL, parsing logic, and caching strategy. No abstraction for swapping providers.
- Files: `app/src/main/java/com/gostupid/launcher/lock/LockData.kt:42-76`
- Impact: Vendor lock-in; cannot test without network; no fallback provider.
- Fix approach: Define `WeatherProvider` interface; inject implementation; add caching abstraction.

**MarketsStore Polling Logic in Composable:**
- Issue: `LockScreen` uses `LaunchedEffect` with `while(true)` loop polling every 60s. This runs on composition, not a proper background worker.
- Files: `app/src/main/java/com/gostupid/launcher/lock/LockScreen.kt:87-98`
- Impact: Stops when composable leaves composition; no WorkManager integration; battery inefficient; no retry/backoff.
- Fix approach: Use `WorkManager` for periodic sync; expose `StateFlow` to UI.

## Known Bugs

**Lock Screen State Race on Screen Off:**
- Symptoms: `LockState.locked = true` set in `GoStupidApp` screen-off receiver, but `MainActivity.onResume()` calls `Lockdown.enforce()` which may conflict. If activity restarts, lock state may desync.
- Files: `app/src/main/java/com/gostupid/launcher/GoStupidApp.kt:16-26`, `app/src/main/java/com/gostupid/launcher/MainActivity.kt:83-87`
- Trigger: Screen off → screen on → unlock flow
- Workaround: None documented

**SpotifyPlayer Link State Not Persisted:**
- Symptoms: `link` state (`Idle`/`Connecting`/`Connected`/`Failed`) lives only in memory. Process death loses connection state; UI shows stale status.
- Files: `app/src/main/java/com/gostupid/launcher/music/Player.kt:36-43`
- Trigger: App killed by system while Spotify connecting
- Workaround: User must re-open Music screen to trigger reconnect

**Maps Camera Animation Jitter During Navigation:**
- Symptoms: `MapController.place()` called every frame by navigation animator (`NavHud`). Uses `moveCamera` (instant) not `easeCamera`. No frame pacing.
- Files: `app/src/main/java/com/gostupid/launcher/maps/MapEngine.kt:134-137`, `app/src/main/java/com/gostupid/launcher/maps/NavHud.kt` (not read but referenced)
- Trigger: Active turn-by-turn navigation
- Workaround: None

**Weather API No Timeout Handling for Slow Responses:**
- Symptoms: `WeatherSource.current()` sets 8s connect/read timeout but no overall deadline. Slow DNS or partial response can block coroutine indefinitely.
- Files: `app/src/main/java/com/gostupid/launcher/lock/LockData.kt:52-57`
- Trigger: Poor network conditions
- Workaround: None

## Security Considerations

**HERE API Key Stored in Plain SharedPreferences:**
- Risk: API key readable by any app with `android.permission.DUMP` (granted to shell/ADB). Key exposed in backup/restore.
- Files: `app/src/main/java/com/gostupid/launcher/maps/Here.kt:81-89`, `AndroidManifest.xml:76-80`
- Current mitigation: `HereKeyReceiver` requires `DUMP` permission
- Recommendations: Use Android Keystore / EncryptedSharedPreferences; rotate key periodically; restrict key in HERE dashboard to app package + SHA-1.

**Spotify Redirect URI and Client ID in Manifest/Code:**
- Risk: `SpotifyConfig.REDIRECT_URI` and client ID embedded in build. If decompiled, attacker can impersonate app.
- Files: `app/src/main/java/com/gostupid/launcher/music/Spotify.kt` (not read but referenced), `Player.kt:53,62`
- Current mitigation: Spotify dashboard validates redirect URI + package + fingerprint
- Recommendations: Use PKCE (already supported by App Remote); store client secret in Keystore if ever needed.

**Device Admin Receiver Exported:**
- Risk: `AdminReceiver` exported with `BIND_DEVICE_ADMIN` permission. Malicious app could trigger `DEVICE_ADMIN_ENABLED` if permission bypassed.
- Files: `AndroidManifest.xml:64-74`
- Current mitigation: System-level permission
- Recommendations: Set `android:exported="false"` (device admin receivers don't need export); verify only system can send.

**Exported Receivers for SMS/MMS with Signature Permissions:**
- Risk: `SmsDeliverReceiver`, `MmsDeliverReceiver` exported but protected by `BROADCAST_SMS`/`BROADCAST_WAP_PUSH` (system signature). Generally safe but surface area.
- Files: `AndroidManifest.xml:150-167`
- Current mitigation: Signature-level permissions
- Recommendations: Keep as-is; ensure `android:exported="true"` is required for default SMS app role.

**WRITE_SETTINGS and WRITE_SECURE_SETTINGS Requested:**
- Risk: `WRITE_SETTINGS` allows modifying system settings (brightness, etc.). `WRITE_SECURE_SETTINGS` is system-only — will be ignored on non-privileged installs but declares intent.
- Files: `AndroidManifest.xml:10,34`
- Current mitigation: `Brightness.canWrite()` guards usage; `Airplane.canSet()`, `MobileData.canSet()` check permissions
- Recommendations: Remove `WRITE_SECURE_SETTINGS` (not usable without platform signature); document `adb shell appops set ... WRITE_SETTINGS allow` requirement clearly.

**Camera/Microphone Access Without Runtime Rationale:**
- Risk: `CAMERA` permission declared; camera used in `CameraScreen` and lock screen. No explanation shown to user before first use.
- Files: `AndroidManifest.xml:29`, `CameraScreen.kt`
- Current mitigation: None
- Recommendations: Show rationale dialog before requesting; handle permanent denial gracefully.

## Performance Bottlenecks

**Map Style JSON Parsed on Every Map Creation:**
- Problem: `GoMap` reads `gostupid-dark.json` from assets and parses on every composition (`map.setStyle(Style.Builder().fromJson(json))`).
- Files: `app/src/main/java/com/gostupid/launcher/maps/MapEngine.kt:297-299`
- Cause: Style loaded per `MapView` instance; no caching across screens.
- Improvement path: Pre-parse style JSON to `MapLibreMap` once; reuse `Style` object; or use `setStyleUri` with local file.

**FlexiblePolyline Encoding/Decoding on Every Route Request:**
- Problem: `HereClient.routes()` encodes corridor polyline for discover; `parseRoutes` decodes each section polyline. No caching.
- Files: `Here.kt:110, 225`
- Cause: CPU-intensive varint encoding/decoding on main dispatcher (via `withContext(Dispatchers.IO)` but still)
- Improvement path: Cache decoded polylines by route ID; use background thread pool; consider native implementation.

**LockScreen Polls Markets/Weather Every 60s Regardless of Visibility:**
- Problem: `LaunchedEffect(Unit)` runs infinite loop even when lock screen not showing (e.g., phone unlocked).
- Files: `LockScreen.kt:87-98`
- Cause: Composition-scoped effect; no lifecycle awareness.
- Improvement path: Move to `WorkManager` with `ExistingPeriodicWorkPolicy.KEEP`; only enqueue when lock screen active.

**Camera Preview Re-created on Every Lens/Exposure/Flash Change:**
- Problem: `LaunchedEffect(camera, lens)`, `LaunchedEffect(camera, exposure)`, `LaunchedEffect(flash)` each trigger camera control calls. Rapid changes queue multiple operations.
- Files: `CameraScreen.kt:170-177`
- Cause: Separate effects for each parameter
- Improvement path: Single `LaunchedEffect(key1 = lens, key2 = exposure, key3 = flash)` or debounce.

**Bitmap Rotation/Processing on UI Thread in Camera:**
- Problem: `Photos.rotate()` and `Photos.mono()` run in `withContext(Dispatchers.Default)` but `ImageProxy.toBitmap()` may allocate large bitmap on heap; no pooling.
- Files: `CameraScreen.kt:183-188`
- Cause: Large bitmap allocations during burst mode (5 shots × 350ms)
- Improvement path: Use `ImageCapture.OutputFileOptions` to save directly to file; process in background with `BitmapPool`.

## Fragile Areas

**Navigation Session Reroute Logic:**
- Files: `app/src/main/java/com/gostupid/launcher/maps/Progress.kt` (not read), `MapsLogicTest.kt:126-133`
- Why fragile: Reroute triggered after 3 fixes off-route (~111m each). GPS drift in urban canyon triggers false reroutes. No hysteresis or snap-to-road.
- Safe modification: Adjust threshold via config; add `LocationManager` road-snapping; test with simulated GPS traces.
- Test coverage: `MapsLogicTest.reroutesAfterThreeFixesOffRoute()` covers basic case only.

**Voice Guidance Prompt Deduplication:**
- Files: `app/src/main/java/com/gostupid/launcher/maps/Voice.kt` (not read), `MapsLogicTest.kt:94-106`
- Why fragile: `VoiceGuide.prompt()` tracks "stage" to avoid repeat prompts. Stage based on maneuver index only — doesn't account for route changes, reroutes, or user stopping/starting.
- Safe modification: Include route ID + maneuver index in stage key; reset on reroute.
- Test coverage: `voicePromptsOncePerStage()` covers happy path only.

**Router Pending Route Cleared by Any Screen:**
- Files: `Router.kt:20`, `MainActivity.kt:128-135`
- Why fragile: `Router.take()` clears pending route. If `LaunchedEffect` in `App` doesn't run before another screen calls `take()`, route lost.
- Safe modification: Use `Channel<Route>` or `SharedFlow` instead of single mutable state.
- Test coverage: None

**LockScreen Music Controls Only Show When Playing on Phone:**
- Files: `LockScreen.kt:120`, `Player.kt:50`
- Why fragile: `SpotifyPlayer.onPhone` checks `remote?.isConnected`. If Spotify Connect playing on speaker, controls hidden even though music active.
- Safe modification: Show controls when `now != null` regardless of `onPhone`; route commands to active device.
- Test coverage: None

**SettingsScreen Recreates Wifi/Bluetooth Objects on Recomposition:**
- Files: `Settings.kt:42-44`
- Why fragile: `remember { Wifi(context) }` creates new instance each recomposition if key changes. `Wifi` holds `WifiManager` reference; `Bluetooth` opens profile proxies in `init`. Leaks if not closed.
- Safe modification: Move to `ViewModel` or `remember` with stable key; ensure `DisposableEffect` closes properly.
- Test coverage: None

## Scaling Limits

**HERE API Free Tier Limits:**
- Current capacity: ~1000 requests/day (HERE Freemium)
- Limit: Autosuggest, discover, geocode, routing all share quota
- Scaling path: Cache aggressively; batch requests; upgrade to paid plan; implement fallback to OpenStreetMap/GraphHopper for routing.

**MapLibre Native Binary Size (arm64 Only):**
- Current capacity: Single ABI (`arm64-v8a`) keeps APK ~smaller
- Limit: Won't run on 32-bit devices (rare now) or x86 emulators
- Scaling path: Add `x86_64` for emulator testing; use App Bundle for dynamic delivery.

**Spotify App Remote Requires Spotify App Installed:**
- Current capacity: Works only on devices with Spotify app
- Limit: No playback on devices without Spotify (tablets, wearables, some regions)
- Scaling path: Implement Spotify Web API playback (Connect) as full fallback; currently only metadata fallback.

**Local-Only Data Storage (SharedPreferences, Files):**
- Current capacity: Notes, weather cache, API keys stored locally
- Limit: No sync across devices; no backup/restore (app has `android:testOnly="true"` which disables backup)
- Scaling path: Implement cloud sync (encrypted) or at least allow backup via `android:allowBackup="true"`.

## Dependencies at Risk

**MapLibre Android SDK 13.8.0:**
- Risk: MapLibre fork of Mapbox; rapid releases; breaking changes between minor versions. 13.x may not receive updates long-term.
- Impact: Map rendering, navigation, styling all depend on it.
- Migration plan: Pin to 13.8.0; monitor MapLibre releases; budget for migration to 14.x or Mapbox GL Native if licensing allows.

**Spotify App Remote 0.8.0 (Local AAR):**
- Risk: Bundled as `spotify-app-remote-release-0.8.0.aar` in `libs/`. Not from Maven. No automatic updates. Spotify may deprecate App Remote SDK.
- Impact: All phone playback functionality.
- Migration plan: Migrate to Spotify SDK from Maven when available; implement Web API playback as primary with App Remote optional.

**Robolectric 4.14.1 / Roborazzi 1.32.2:**
- Risk: Robolectric tracks Android SDK; 4.14.1 targets API 34. App uses `compileSdk=35`. Gap will grow.
- Impact: Unit/screenshot tests may fail on new APIs.
- Migration plan: Update Robolectric with each Android SDK release; migrate screenshot tests to Compose Preview / Paparazzi if Roborazzi unmaintained.

**Compose BOM 2024.12.01:**
- Risk: Monthly BOM releases; 2024.12 is recent but will age.
- Impact: All Compose libraries.
- Migration path: Update BOM quarterly; test for breaking changes in `material3`, `ui`, `foundation`.

## Missing Critical Features

**No Offline Map Support:**
- Problem: `MapLibre` requires network for tiles. No MBTiles/offline region download.
- Blocks: Navigation in dead zones; international travel without data.

**No Contact Search Index:**
- Problem: `ContactsBrowser` loads all contacts into memory; filters in-memory. No search index for large contact lists.
- Blocks: Usable contact lookup on 1000+ contacts.

**No Settings Persistence for User Preferences:**
- Problem: Lens, flash, mono, exposure, mode in `CameraScreen` reset on reopen. Lock screen markets watchlist/portfolio not persisted separately from `MarketsStore`.
- Blocks: Personalization; user expectations.

**No Automated Testing for Camera/Map/Bluetooth/WiFi:**
- Problem: Hardware-dependent features have no tests. `ScreenshotTest`s only verify rendering.
- Blocks: Regression detection for core features.

## Test Coverage Gaps

**CameraScreen — Zero Unit/Integration Tests:**
- What's not tested: Camera lifecycle, capture flow, burst/timer modes, photo roll, mono filter, exposure/lens controls.
- Files: `app/src/main/java/com/gostupid/launcher/camera/CameraScreen.kt`, `Photos.kt`
- Risk: Camera crashes on device rotation, permission denial, storage full, hardware unavailable.
- Priority: High

**LockScreen — No Tests:**
- What's not tested: Unlock drag gesture, torch long-press, camera tap, weather/markets refresh, music controls, alarm display.
- Files: `app/src/main/java/com/gostupid/launcher/lock/LockScreen.kt`, `LockData.kt`
- Risk: Lock screen bypass; stale data; crash on unlock.
- Priority: High

**Bluetooth/WiFi/Mobile Radios — No Tests:**
- What's not tested: `Wifi.connect()`, `forget()`, scan; `Bluetooth.pair()`, profile connections; `MobileData.set()`, `Airplane.set()`.
- Files: `app/src/main/java/com/gostupid/launcher/system/Radios.kt`
- Risk: Permission failures; device owner checks; deprecated API usage (`WifiConfiguration`).
- Priority: Medium

**SpotifyPlayer — No Tests:**
- What's not tested: Connection flow, fallback to Web API, playback controls, shuffle/repeat, image loading, sign out.
- Files: `app/src/main/java/com/gostupid/launcher/music/Player.kt`, `Spotify.kt`, `MusicStore.kt`
- Risk: Auth failures; token expiry; remote disconnection; UI shows stale state.
- Priority: High

**Navigation/Voice — Partial Coverage Only:**
- What's not tested: Reroute during navigation; voice prompt timing with GPS noise; transit/walk/bike modes; arrival detection; background navigation.
- Files: `app/src/main/java/com/gostupid/launcher/maps/Progress.kt`, `Voice.kt`, `NavHud.kt`
- Risk: Missed turns; duplicate prompts; battery drain.
- Priority: Medium

**Settings/Display/Brightness — No Tests:**
- What's not tested: Brightness permission flow; auto toggle; step buttons; Wi-Fi/Bluetooth/Mobile screens.
- Files: `app/src/main/java/com/gostupid/launcher/Settings.kt`, `settings/*.kt`
- Risk: Settings crashes; permission denial not handled.
- Priority: Medium

---

*Concerns audit: 2026-11-30*

---
last_mapped_commit: 4869218ef6dec8638bc42a8cd767ad688908b53b
last_mapped_at: 2026-11-30
---
<!-- refreshed: 2026-11-30 -->
# Architecture

**Analysis Date:** 2026-11-30

## System Overview

```text
┌─────────────────────────────────────────────────────────────────────────────┐
│                           GoStupid Application                               │
│                    (Single Activity: MainActivity)                          │
├─────────────────────────────────────────────────────────────────────────────┤
│  ┌──────────┐  ┌──────────┐  ┌──────────┐  ┌──────────┐  ┌─────────────┐   │
│  │  Home    │  │  Tools   │  │  Notes   │  │Settings  │  │  Calculator │   │
│  │  Screen  │  │  Screen  │  │  Screen  │  │  Screen  │  │  Screen     │   │
│  └────┬─────┘  └────┬─────┘  └────┬─────┘  └────┬─────┘  └──────┬──────┘   │
│       │             │             │             │                │          │
│       ▼             ▼             ▼             ▼                ▼          │
│  ┌─────────────────────────────────────────────────────────────────────┐    │
│  │                    Composable Screen Layer (Jetpack Compose)         │    │
│  │  ┌─────────┐ ┌─────────┐ ┌─────────┐ ┌─────────┐ ┌───────────────┐  │    │
│  │  │ Phone   │ │Contacts │ │Messages │ │ Camera  │ │ Clock         │  │    │
│  │  │ Screen  │ │ Browser │ │ Screen  │ │ Screen  │ │ Screen        │  │    │
│  │  └────┬────┘ └────┬────┘ └────┬────┘ └────┬────┘ └───────┬──────┘  │    │
│  │       │           │           │           │               │         │    │
│  │  ┌────▼────┐ ┌────▼────┐ ┌────▼────┐ ┌────▼────┐ ┌───────▼──────┐  │    │
│  │  │ Maps    │ │ Music   │ │ Finance │ │ Lock    │ │ System Ctrl │  │    │
│  │  │ Screen  │ │ Screen  │ │ Screen  │ │ Screen  │ │ (WiFi/BT/..) │  │    │
│  │  └────┬────┘ └────┬────┘ └────┬────┘ └────┬────┘ └────────────┘  │    │
│  └───────┼───────────┼───────────┼───────────┼───────────────────────┘    │
│          │           │           │           │                            │
│          ▼           ▼           ▼           ▼                            │
│  ┌─────────────────────────────────────────────────────────────────────┐    │
│  │                      Service / Repository Layer                      │    │
│  │  ┌────────────┐ ┌────────────┐ ┌────────────┐ ┌──────────────────┐  │    │
│  │  │ContactsRepo│ │Sms / Calls │ │MarketsStore│ │ SpotifyPlayer    │  │    │
│  │  └────────────┘ └────────────┘ └────────────┘ └──────────────────┘  │    │
│  │  ┌────────────┐ ┌────────────┐ ┌────────────┐ ┌──────────────────┐  │    │
│  │  │ MapEngine  │ │ HereClient │ │ AlarmStore │ │ MusicCache       │  │    │
│  │  │ MapCtrl    │ │ Transit    │ │ TimerState │ │ Covers           │  │    │
│  │  └────────────┘ └────────────┘ └────────────┘ └──────────────────┘  │    │
│  └─────────────────────────────────────────────────────────────────────┘    │
│          │           │           │           │                            │
│          ▼           ▼           ▼           ▼                            │
│  ┌─────────────────────────────────────────────────────────────────────┐    │
│  │                    Android Platform / External SDKs                  │    │
│  │  MapLibre  •  CameraX  •  Spotify App Remote  •  Android System APIs │    │
│  └─────────────────────────────────────────────────────────────────────┘    │
└─────────────────────────────────────────────────────────────────────────────┘
```

## Component Responsibilities

| Component | Responsibility | File |
|-----------|----------------|------|
| `GoStupidApp` | Application class; registers screen-off receiver to lock on wake | `app/src/main/java/com/gostupid/launcher/GoStupidApp.kt` |
| `MainActivity` | Single Activity; owns navigation state, lock screen overlay, status bar, quick panel | `app/src/main/java/com/gostupid/launcher/MainActivity.kt` |
| `Router` | Cross-app navigation via sealed `Route` types (Conversation, Dial, Camera) | `app/src/main/java/com/gostupid/launcher/ui/Router.kt` |
| `Screen` enum | Defines all app tabs/screens; drives bottom nav and tab state | `app/src/main/java/com/gostupid/launcher/MainActivity.kt:118` |
| `LockState` | Global lock state (locked, camera mode); survives config changes | `app/src/main/java/com/gostupid/launcher/lock/LockData.kt` |
| `Status` + `rememberStatus()` | Live time, date, network, battery; updates every 2s via Compose state | `app/src/main/java/com/gostupid/launcher/Status.kt` |
| `ScreenChrome` | Per-screen title + back action via CompositionLocal | `app/src/main/java/com/gostupid/launcher/ui/Common.kt:126` |
| `Notice` | In-app toast replacement (greyscale, no system colours) | `app/src/main/java/com/gostupid/launcher/ui/Common.kt:88` |
| `GoTheme` | Monochrome Material3 theme; no accent colour leakage | `app/src/main/java/com/gostupid/launcher/ui/Common.kt:78` |
| `MapController` | MapLibre abstraction: routes, pins, puck, transit, camera control | `app/src/main/java/com/gostupid/launcher/maps/MapEngine.kt:46` |
| `HereClient` | HERE API integration: geocoding, routing, transit, autosuggest | `app/src/main/java/com/gostupid/launcher/maps/Here.kt` |
| `NavigationSession` | Turn-by-turn state: progress, reroute, voice guidance | `app/src/main/java/com/gostupid/launcher/maps/NavHud.kt` |
| `SpotifyPlayer` | Playback control via Spotify App Remote; device connection management | `app/src/main/java/com/gostupid/launcher/music/Player.kt` |
| `SpotifyApi` / `SpotifyTokens` | Web API calls + PKCE auth token exchange | `app/src/main/java/com/gostupid/launcher/music/Spotify.kt` |
| `MusicCache` | Offline-first library/tracks/results cache (SharedPreferences + JSON) | `app/src/main/java/com/gostupid/launcher/music/MusicStore.kt` |
| `MarketsStore` | Market data (indices, watchlist, holdings, headlines) via Twelve Data | `app/src/main/java/com/gostupid/launcher/finance/Markets.kt` |
| `AlarmStore` / `TimerState` / `Stopwatch` | Persistent clock features (SharedPreferences) | `app/src/main/java/com/gostupid/launcher/clock/Alarms.kt` `Timers.kt` |
| `ContactsRepository` | Read/write ContactsContract provider (permission-gated) | `app/src/main/java/com/gostupid/launcher/contacts/Contacts.kt` |
| `Sms` / `Calls` | SMS/MMS send/receive + call log via ContentProviders | `app/src/main/java/com/gostupid/launcher/messages/Sms.kt` `app/src/main/java/com/gostupid/launcher/phone/Calls.kt` |
| `Wifi` / `Bluetooth` / `Brightness` / `Sound` / `Airplane` / `MobileData` | System control wrappers (device-owner features gated by permissions) | `app/src/main/java/com/gostupid/launcher/system/Radios.kt` |
| `SystemTheme` | Monochrome system palette + black wallpaper (requires WRITE_SECURE_SETTINGS) | `app/src/main/java/com/gostupid/launcher/system/SystemTheme.kt` |

## Pattern Overview

**Overall:** Single-Activity Jetpack Compose app with **screen-per-tab** architecture. All screens are Composable functions driven by a central `MainActivity` that holds navigation state (`screen`, `tab`) and global overlays (lock screen, quick panel, notices).

**Key Characteristics:**
- **State hoisted to Activity**: `screen`, `tab`, `LockState`, `Router.pending` live in `MainActivity` or `rememberSaveable`
- **Repository pattern**: Data sources (Contacts, SMS, Calls, Markets, Music) wrapped in Kotlin classes with `runCatching` for permission safety
- **CompositionLocal for cross-cutting UI**: `ScreenChrome`, `LocalChrome`, `LocalImmersive` provide screen-scoped title/back/immersive state
- **Side effects in LaunchedEffect**: Periodic refresh (status, markets, timer, stopwatch), background work (Spotify connect, map style load)
- **Permission-gated system APIs**: All platform calls wrapped in `runCatching`; UI explains missing permissions (e.g., brightness, airplane mode)
- **Offline-first caching**: Music library, market quotes, map tiles cached locally; stale data shown with "offline" indicator

## Layers

**UI Layer (Composable Screens):**
- Purpose: Render screens, handle user input, observe state
- Location: `app/src/main/java/com/gostupid/launcher/**/*.kt` (top-level + subpackages)
- Contains: `@Composable` functions for each screen (Home, Tools, Notes, Settings, Calculator, Display, Maps, WiFi, Bluetooth, Mobile, Markets, Phone, Contacts, Messages, Camera, Clock, Music)
- Depends on: State holders, repositories, system wrappers
- Used by: `MainActivity` (screen switcher)

**State & Navigation Layer:**
- Purpose: Global app state, cross-screen navigation, lock screen logic
- Location: `MainActivity.kt`, `Router.kt`, `LockData.kt`, `Status.kt`, `Common.kt` (`ScreenChrome`, `Notice`, `GoTheme`)
- Contains: `Screen` enum, `Router` object, `LockState` object, `rememberStatus()`, `ScreenChrome` class
- Depends on: Android Context, KeyguardManager
- Used by: All screens

**Repository / Service Layer:**
- Purpose: Encapsulate data access, external APIs, platform services
- Location: Subpackages under `com.gostupid.launcher`:
  - `contacts/Contacts.kt` → `ContactsRepository`
  - `messages/Sms.kt` → `Sms` (send/receive/list)
  - `phone/Calls.kt` → `Calls` (log, recent)
  - `finance/Markets.kt` → `MarketsStore`
  - `music/Player.kt` → `SpotifyPlayer`, `SpotifyApi`, `SpotifyTokens`, `MusicCache`
  - `maps/MapEngine.kt` → `MapController`, `HereClient`, `NavigationSession`
  - `clock/Alarms.kt` → `AlarmStore`
  - `clock/Timers.kt` → `TimerState`
  - `clock/Ring.kt` → `Stopwatch`
  - `system/Radios.kt` → `Wifi`, `Bluetooth`, `Brightness`, `Sound`, `Airplane`, `MobileData`, `Torch`
  - `system/SystemTheme.kt` → `SystemTheme`
  - `camera/Photos.kt` → `CameraScreen`, `Photos` (CameraX wrapper)
- Depends on: Android platform APIs, external SDKs (MapLibre, Spotify App Remote, HERE REST, Twelve Data)
- Used by: UI Layer

**Platform / External SDK Layer:**
- Purpose: Native Android capabilities and third-party SDKs
- Contains:
  - **MapLibre** (`org.maplibre.android`): Map rendering, style, GeoJSON sources
  - **CameraX** (`androidx.camera`): Camera preview, capture
  - **Spotify App Remote** (`spotify-app-remote-release-0.8.0.aar`): Playback control via Spotify app
  - **HERE REST API** (via `HereClient`): Geocoding, routing, transit, autosuggest
  - **Twelve Data** (via `MarketsStore`): Market quotes, headlines
  - **Android System APIs**: Telephony, WiFi, Bluetooth, AlarmManager, ContactsContract, SMS/MMS, Camera, Notifications

## Data Flow

### Primary Request Path: App Launch → Home Screen

1. **Application start** (`GoStupidApp.onCreate()`) — Registers `ACTION_SCREEN_OFF` receiver to lock on wake (`app/src/main/java/com/gostupid/launcher/GoStupidApp.kt:16`)
2. **Activity created** (`MainActivity.onCreate()`) — Sets up full-screen, hides system bars, handles incoming intents (dial, SMS), sets Compose content (`app/src/main/java/com/gostupid/launcher/MainActivity.kt:64`)
3. **Compose root** (`App` composable) — Initializes `screen`/`tab` state (`Screen.Home`), `Status`, `ScreenChrome`, `Router.pending` observer (`app/src/main/java/com/gostupid/launcher/MainActivity.kt:116`)
4. **Home screen rendered** (`HomeScreen`) — Shows clock, date, tool list (`app/src/main/java/com/gostupid/launcher/HomeScreens.kt:22`)
5. **User taps tool** → `open(Screen.X)` → `screen` state updates → Compose recomposes target screen

### Cross-App Navigation (Dial / Message / Camera)

1. **External intent** received in `MainActivity.handle()` (`app/src/main/java/com/gostupid/launcher/MainActivity.kt:90`)
2. **Route created**: `Route.Dial(number)` or `Route.Conversation(address)` or `Route.Camera`
3. **Router.go(route)** sets `Router.pending` (`app/src/main/java/com/gostupid/launcher/ui/Router.kt:17`)
4. **LaunchedEffect in `App`** observes `Router.pending`, calls `open(Screen.Phone)` / `open(Screen.Messages)` / `open(Screen.Camera)` (`app/src/main/java/com/gostupid/launcher/MainActivity.kt:128`)
5. **Target screen opens** with pre-filled data (keypad number, conversation address)

### Lock Screen Flow

1. **Screen off** → `GoStupidApp` receiver sets `LockState.locked = true`, starts `MainActivity` (`GoStupidApp.kt:19`)
2. **Activity resumes** → `Lockdown.enforce()` ensures device admin (`app/src/main/java/com/gostupid/launcher/Lockdown.kt`)
3. **Compose renders** → `LockScreen` composable shown over everything when `LockState.locked` (`MainActivity.kt:198`)
4. **Unlock** → `onUnlock` calls `KeyguardManager.requestDismissKeyguard()` → callback sets `LockState.locked = false` (`MainActivity.kt:103`)

### Maps Navigation Flow

1. **User searches** → `HereClient.autosuggest()` → suggestions shown (`maps/Panels.kt`)
2. **Select place** → `HereClient.routes()` → `Route` objects with polyline, maneuvers, speed limits (`maps/Here.kt`)
3. **Start navigation** → `NavigationSession` created with route, mode (`maps/NavHud.kt:120`)
4. **Location updates** → `NavigationSession.update(fix)` → progress, reroute flag, voice prompts (`maps/NavHud.kt:150`)
5. **MapController** renders route, puck, transit layers; camera follows via `place()` / `ease()` (`maps/MapEngine.kt:135`)

### Music Playback Flow

1. **Sign in** → PKCE flow via Spotify app or WebView → `SpotifyTokens.exchange()` → access/refresh tokens stored (`music/Spotify.kt:124`)
2. **Library load** → `SpotifyApi.library()` → `MusicCache.library` (persisted JSON) (`music/MusicStore.kt:321`)
3. **Play track** → `SpotifyPlayer.play(context, PlayRequest)` → Spotify App Remote `playerApi.play()` (`music/Player.kt:100`)
4. **Periodic refresh** → `SpotifyPlayer.refresh()` every 4s (playing) / 8s (paused) → updates `NowPlaying` state (`music/MusicScreen.kt:281`)
5. **Mini player** shown on all tabs when `SpotifyPlayer.now != null` (`music/MusicScreen.kt:309`)

### System Control Flow (WiFi / Bluetooth / Brightness)

1. **User opens Settings** → `SettingsScreen` creates `Wifi(context)`, `Bluetooth(context)` (`Settings.kt:42`)
2. **Toggle** → `wifi.setEnabled(true)` / `bluetooth.setEnabled(true)` → wrapped in `runCatching` (`Radios.kt:43`)
3. **Device-owner features** (join network, forget, airplane mode) → permission check `canSet(context)` → if denied, UI shows `adb` command to grant (`Radios.kt:256`, `Settings.kt:90`)

**State Management:**
- **Global mutable state**: `LockState` (object), `Router.pending` (object), `Notice` (object) — survive recomposition via `mutableStateOf`
- **Screen-scoped state**: `rememberSaveable` for `screen`, `tab`, `number` (keypad), `query` (music search)
- **Repository state**: `MarketsStore.quotes` (mutable map), `MusicCache.library/tracks/results` (mutable maps), `AlarmStore.alarms` (list), `TimerState.phase/totalMs` (object vars)
- **Periodic refresh**: `LaunchedEffect(Unit)` with `delay()` loops for status (2s), markets (60s), timer (200ms), stopwatch (31ms), music (4-8s)

## Key Abstractions

**Route (sealed interface):**
- Purpose: Type-safe cross-app navigation commands
- Examples: `Route.Conversation("+15551234")`, `Route.Dial("5551234")`, `Route.Camera`
- Pattern: `Router.go(route)` sets pending; `Router.take<Route.Dial>()` consumes in target screen
- File: `app/src/main/java/com/gostupid/launcher/ui/Router.kt:8`

**MapController:**
- Purpose: Encapsulate MapLibre map operations behind a clean API
- Examples: `showRoutes()`, `showPins()`, `showPuck()`, `place()`, `ease()`, `fit()`, `setPadding()`
- Pattern: Internal constructor; created once in `GoMap` composable via `onReady` callback
- File: `app/src/main/java/com/gostupid/launcher/maps/MapEngine.kt:46`

**ScreenChrome (CompositionLocal):**
- Purpose: Let child screens own the header (title + back action)
- Pattern: `LocalChrome provides ScreenChrome()` in parent; `ScreenTitle(title)` / `InnerBack(enabled, onBack)` in child
- File: `app/src/main/java/com/gostupid/launcher/ui/Common.kt:126`

**MarketsStore:**
- Purpose: Fetch, cache, and expose market data (indices, watchlist, holdings, headlines)
- Pattern: `refresh()` calls Twelve Data API; `quotes` map cached; `watchlist`/`holdings` from SharedPreferences
- File: `app/src/main/java/com/gostupid/launcher/finance/Markets.kt:60`

**SpotifyPlayer:**
- Purpose: Singleton playback controller via Spotify App Remote
- Pattern: `connect(context)` → `playerApi`; `play()`, `togglePlay()`, `next()`, `seek()`, `jump()`; `now` state updated periodically
- File: `app/src/main/java/com/gostupid/launcher/music/Player.kt:35`

## Entry Points

**MainActivity** (`app/src/main/java/com/gostupid/launcher/MainActivity.kt:63`):
- Location: `com.gostupid.launcher.MainActivity`
- Triggers: `HOME` intent (launcher), `DIAL`/`VIEW tel:` (phone), `SENDTO`/`SEND sms:` (messages), `SCREEN_OFF` broadcast (lock screen)
- Responsibilities: Full-screen setup, intent routing, Compose root, lock screen overlay, quick panel, status bar

**GoStupidApp** (`app/src/main/java/com/gostupid/launcher/GoStupidApp.kt:12`):
- Location: `com.gostupid.launcher.GoStupidApp`
- Triggers: Process start, `ACTION_SCREEN_OFF` broadcast
- Responsibilities: Register screen-off receiver to lock on wake

**InCallService** (`app/src/main/java/com/gostupid/launcher/phone/GoInCallService.kt`):
- Location: `com.gostupid.launcher.phone.GoInCallService`
- Triggers: Incoming/outgoing calls via Telecom framework
- Responsibilities: In-call UI (`InCallActivity`), call state forwarding to `Sound.inCall()`

**SmsDeliverReceiver / MmsDeliverReceiver** (`app/src/main/java/com/gostupid/launcher/messages/Sms.kt`):
- Triggers: `SMS_DELIVER`, `WAP_PUSH_DELIVER` broadcasts
- Responsibilities: Write incoming SMS/MMS to provider, show `Notice`

**AlarmReceiver / AlarmBootReceiver** (`app/src/main/java/com/gostupid/launcher/clock/Alarms.kt`):
- Triggers: AlarmManager exact alarms, `BOOT_COMPLETED`/`TIME_SET`/`TIMEZONE_CHANGED`
- Responsibilities: Fire `RingService` + `RingActivity` for alarm ringing

**DeviceAdminReceiver** (`app/src/main/java/com/gostupid/launcher/AdminReceiver.kt`):
- Triggers: Device admin enable/disable
- Responsibilities: Gate privileged APIs (WiFi network add, airplane mode, mobile data)

## Architectural Constraints

- **Threading:** Main thread for all Compose UI; `Dispatchers.IO` for repository work (e.g., `recentCalls`, `ContactsRepository.all()`); `LaunchedEffect` coroutines for periodic refresh
- **Global state:** `LockState` (object), `Router.pending` (object), `Notice` (object) — module-level singletons with `mutableStateOf`
- **Circular imports:** None detected; clear layering (UI → State/Repo → Platform)
- **Single Activity:** All screens are Composables; no Fragments; navigation via state (`screen`, `tab`)
- **Permission gating:** All platform APIs wrapped in `runCatching`; missing permissions return empty/false; UI explains `adb` grants
- **Device owner features:** WiFi network join/forget, airplane mode, mobile data toggle only work when `canSet(context)` (granted via `adb shell dpm set-device-owner`)
- **Fixed signing key:** Debug keystore checked in (`app/signing/gostupid-debug.keystore`) so `adb install -r` updates device-owner app and Spotify SHA-1 stays valid (`app/build.gradle.kts:24`)

## Anti-Patterns

### Direct Platform Calls in Composables

**What happens:** Some composables call Android system services directly (e.g., `KeyguardManager`, `AlarmManager`, `ConnectivityManager`) instead of using repository wrappers.
**Why it's wrong:** Harder to test; mixes UI and platform concerns; bypasses permission-gating pattern.
**Do this instead:** Move to repository/service classes (e.g., `Status.kt` does this correctly with `rememberStatus()`). See `LockScreen.kt:90` using `AlarmManager` directly — should extract to `AlarmStore` or similar.

### Mutable State in Objects Without Thread Safety

**What happens:** `LockState`, `Router`, `Notice`, `SpotifyPlayer`, `TimerState`, `Stopwatch` use plain `mutableStateOf` / vars on objects.
**Why it's wrong:** Safe on main thread only; background coroutines (e.g., `SpotifyPlayer.refresh()`) mutate state without synchronization.
**Do this instead:** All mutations already happen on main thread via `LaunchedEffect` / Compose — document this constraint. Consider `Mutex` if background threads ever mutate.

### Large Composable Files

**What happens:** `MusicScreen.kt` (775 lines), `MainActivity.kt` (269 lines), `LockScreen.kt` (278 lines), `MapEngine.kt` (306 lines) contain multiple screens/logic.
**Why it's wrong:** Hard to navigate, test, and reuse; violates single responsibility.
**Do this instead:** Split into smaller composables per feature (e.g., `MusicScreen.kt` → `MusicHome.kt`, `MusicSignIn.kt`, `MusicLibrary.kt`, `MusicSearch.kt`, `MusicPlaying.kt` — already partially done with private composables but could be separate files).

### Hardcoded Strings for Permissions

**What happens:** Permission strings like `"android.permission.WRITE_SECURE_SETTINGS"` used directly in `SystemTheme.kt:44`, `Radios.kt:254`, `Radios.kt:268`.
**Why it's wrong:** No compile-time checking; typo-prone; hard to audit.
**Do this instead:** Use `Manifest.permission.WRITE_SECURE_SETTINGS` constant (available for most) or define constants in a `Permissions` object.

## Error Handling

**Strategy:** Fail-soft with user-facing `Notice` toasts. All platform/external calls wrapped in `runCatching`; exceptions caught, logged via `Notice.show(message)`, empty/fallback data returned.

**Patterns:**
- `runCatching { ... }.getOrDefault(emptyList())` — repositories (Contacts, Calls, SMS)
- `runCatching { ... }.getOrNull()` — optional values (battery, network)
- `runCatching { ... }.onFailure { Notice.show(it.message) }` — user actions (WiFi connect, Bluetooth pair, music play)
- `LaunchedEffect` with `try/catch` — background refresh (markets, music library, timer)
- Permission checks via `context.checkSelfPermission(...) == PERMISSION_GRANTED` before calling APIs

## Cross-Cutting Concerns

**Logging:** None (no Timber/Logcat wrapper). Debug via `Notice.show()` in UI or `runCatching` `onFailure`. Production builds would need a logging abstraction.

**Validation:** Input validation minimal; phone numbers normalized via `PhoneNumberUtils` in `Contacts.kt:93`; search queries trimmed in `MusicScreen.kt:483`.

**Authentication:** 
- Spotify: PKCE flow (App Remote preferred, WebView fallback); tokens stored in `SharedPreferences` (`SpotifyTokens.kt`)
- HERE API: Key delivered via broadcast `HereKeyReceiver` (requires `DUMP` permission, set via `adb`) (`maps/Here.kt`)
- Twelve Data: Key delivered via `MarketsKeyReceiver` (same pattern) (`finance/Markets.kt`)

**System Theming:** `SystemTheme.apply()` sets black wallpaper + monochrome palette (requires `WRITE_SECURE_SETTINGS` granted via `adb`) (`SystemTheme.kt:20`)

---

*Architecture analysis: 2026-11-30*

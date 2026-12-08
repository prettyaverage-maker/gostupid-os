---
last_mapped_commit: 4869218ef6dec8638bc42a8cd767ad688908b53b
last_mapped_at: 2026-11-30
---
# Codebase Structure

**Analysis Date:** 2026-11-30

## Directory Layout

```
gostupid-os/
├── app/                                    # Android app module
│   ├── build.gradle.kts                    # Build config (compose, MapLibre, Spotify, Robolectric)
│   ├── libs/
│   │   └── spotify-app-remote-release-0.8.0.aar   # Spotify App Remote (local AAR)
│   ├── screenshots/                        # Design reference screenshots (not bundled)
│   ├── signing/
│   │   └── gostupid-debug.keystore         # Fixed debug keystore (checked in)
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml         # Permissions, components, intent filters
│       │   ├── assets/
│       │   │   └── map/
│       │   │       └── gostupid-dark.json  # MapLibre style (monochrome)
│       │   ├── java/com/gostupid/launcher/ # Main package
│       │   │   ├── camera/                 # Camera feature
│       │   │   │   ├── CameraScreen.kt     # Camera preview + capture UI
│       │   │   │   └── Photos.kt           # CameraX wrapper, photo gallery
│       │   │   ├── clock/                  # Clock feature (alarms, timer, stopwatch)
│       │   │   │   ├── Alarms.kt           # AlarmStore, AlarmReceiver, RingService/Activity
│       │   │   │   ├── ClockScreen.kt      # Tabbed UI (Alarm/Timer/Stopwatch)
│       │   │   │   ├── Ring.kt             # Stopwatch implementation
│       │   │   │   └── Timers.kt           # TimerState (persistent)
│       │   │   ├── contacts/               # Contacts feature
│       │   │   │   ├── Contacts.kt         # Contact model, ContactsRepository
│       │   │   │   └── ContactsScreen.kt   # ContactsBrowser (search, list, detail)
│       │   │   ├── finance/                # Markets/finance feature
│       │   │   │   ├── Markets.kt          # MarketsStore, Quote, Portfolio, Twelve Data API
│       │   │   │   └── MarketsScreen.kt    # Watchlist, holdings, indices UI
│       │   │   ├── lock/                   # Lock screen feature
│       │   │   │   ├── LockData.kt         # LockState (locked, camera)
│       │   │   │   └── LockScreen.kt       # Lock UI (time, weather, markets, music, torch)
│       │   │   ├── maps/                   # Maps/navigation feature
│       │   │   │   ├── Here.kt             # HereClient (HERE REST API: geocode, routing, transit)
│       │   │   │   ├── Location.kt         # LatLng, Place, Fix, Suggestion, Transit models
│       │   │   │   ├── MapEngine.kt        # MapController, GoMap composable (MapLibre)
│       │   │   │   ├── MapsScreen.kt       # Main maps UI (search, saved, navigate)
│       │   │   │   ├── NavHud.kt           # NavigationSession, VoiceGuide, RouteTracker, UI
│       │   │   │   ├── Panels.kt           # Bottom sheets (search, place, route, transit)
│       │   │   │   ├── Progress.kt         # Route progress HUD (speed, limit, next turn)
│       │   │   │   ├── SavedPlaces.kt      # Saved places persistence
│       │   │   │   ├── Transit.kt          # Transit routing models + parsing
│       │   │   │   ├── Ui.kt               # Map UI helpers (compass, scale, attribution)
│       │   │   │   └── Voice.kt            # TTS voice guidance
│       │   │   ├── messages/               # SMS/MMS feature
│       │   │   │   ├── MessagesScreen.kt   # Conversation list + thread UI
│       │   │   │   ├── Sms.kt              # Sms send/receive, receivers, ContentProvider
│       │   │   │   ├── EXTRA_ADDRESS.kt    # Intent extra constant
│       │   │   │   └── RespondViaMessageService.kt
│       │   │   ├── music/                  # Music/Spotify feature
│       │   │   │   ├── MusicScreen.kt      # Main entry (setup → signin → home)
│       │   │   │   ├── MusicStore.kt       # MusicCache (library, tracks, results, query)
│       │   │   │   ├── Player.kt           # SpotifyPlayer (App Remote playback control)
│       │   │   │   └── Spotify.kt          # SpotifyApi, SpotifyTokens, PKCE auth, config
│       │   │   ├── phone/                  # Phone/dialer feature
│       │   │   │   ├── Calls.kt            # Call log, recent calls
│       │   │   │   ├── InCallActivity.kt   # Active call UI
│       │   │   │   ├── PhoneScreen.kt      # Tabbed (Recents/Contacts/Keypad)
│       │   │   │   └── GoInCallService.kt  # Telecom InCallService implementation
│       │   │   ├── settings/               # Settings feature
│       │   │   │   ├── BluetoothScreen.kt  # Bluetooth devices, pairing
│       │   │   │   ├── MobileScreen.kt     # Mobile network info, data toggle
│       │   │   │   ├── SettingsUi.kt       # Shared UI: SettingRow, ToggleRow, Switch, SignalBars
│       │   │   │   ├── SettingsScreen.kt   # Main settings list
│       │   │   │   └── WifiScreen.kt       # WiFi networks, join/forget
│       │   │   ├── system/                 # System control wrappers
│       │   │   │   ├── Radios.kt           # Wifi, Bluetooth, Brightness, Sound, Airplane, MobileData, Torch
│       │   │   │   └── SystemTheme.kt      # Monochrome palette, black wallpaper
│       │   │   ├── ui/                     # Shared UI primitives
│       │   │   │   ├── Common.kt           # GoTheme, Notice, ScreenChrome, SearchField, RoundAction, PillButton
│       │   │   │   └── Router.kt           # Route sealed interface, Router object
│       │   │   ├── AdminReceiver.kt        # Device admin receiver
│       │   │   ├── Calculator.kt           # Calculator screen
│       │   │   ├── GoStupidApp.kt          # Application class (screen-off receiver)
│       │   │   ├── HomeScreens.kt          # HomeScreen, ToolsScreen, Tool list
│       │   │   ├── Lockdown.kt             # Device owner enforcement
│       │   │   ├── MainActivity.kt         # Single Activity, navigation, overlays
│       │   │   ├── Notes.kt                # Simple notes screen (SharedPreferences)
│       │   │   ├── Status.kt               # Status model + rememberStatus()
│       │   │   ├── Style.kt                # Colors, Type, Space design tokens
│       │   │   └── Tools.kt                # Tool model (Internal/External), AllTools
│       │   └── res/                        # Android resources (values, xml, drawable)
│       │       ├── values/
│       │       │   ├── colors.xml          # Monochrome colors (unused; Style.kt used)
│       │       │   ├── strings.xml         # App name
│       │       │   └── themes.xml          # Theme.GoStupid (no action bar)
│       │       ├── xml/
│       │       │   ├── device_admin.xml    # Device admin policies
│       │       │   └── backup_rules.xml    # Data backup rules
│       │       └── drawable/               # Icons (launcher, etc.)
│       └── test/
│           └── java/com/gostupid/launcher/
│               ├── apps/
│               │   ├── AppsLogicTest.kt    # HomeScreens tool logic
│               │   ├── AppsScreenshotTest.kt # Compose screenshot tests
│               │   ├── ClockTest.kt        # Clock logic tests
│               │   └── MusicTest.kt        # Music logic tests
│               ├── lock/
│               │   ├── SettingsLockLogicTest.kt
│               │   └── SettingsLockScreenshotTest.kt
│               ├── maps/
│               │   ├── HereParsingTest.kt  # HERE JSON parsing
│               │   ├── MapsLogicTest.kt    # Routing, navigation, voice, HUD logic
│               │   ├── MapsScreenshotTest.kt
│               │   └── TransitTest.kt
│               └── ScreenshotTest.kt       # Base screenshot test config
├── .gitignore
└── .planning/
    └── codebase/
        ├── ARCHITECTURE.md
        └── STRUCTURE.md
```

## Directory Purposes

**app/src/main/java/com/gostupid/launcher/ (root):**
- Purpose: Core app entry points, global state, shared models
- Contains: `MainActivity.kt`, `GoStupidApp.kt`, `HomeScreens.kt`, `Settings.kt`, `Notes.kt`, `Calculator.kt`, `Tools.kt`, `Status.kt`, `Style.kt`, `Lockdown.kt`
- Key files: `MainActivity.kt` (navigation root), `GoStupidApp.kt` (screen-off receiver), `Router.kt` (cross-app navigation)

**app/src/main/java/com/gostupid/launcher/camera/:**
- Purpose: Camera preview, capture, photo gallery
- Contains: `CameraScreen.kt` (Compose UI), `Photos.kt` (CameraX + MediaStore)
- Key files: `CameraScreen.kt` (secure + regular modes)

**app/src/main/java/com/gostupid/launcher/clock/:**
- Purpose: Alarms, timer, stopwatch with persistence
- Contains: `Alarms.kt` (AlarmStore, receivers, ring service), `ClockScreen.kt` (tabbed UI), `Timers.kt` (TimerState), `Ring.kt` (Stopwatch)
- Key files: `Alarms.kt` (full alarm lifecycle), `ClockScreen.kt` (wheel pickers)

**app/src/main/java/com/gostupid/launcher/contacts/:**
- Purpose: Read/write device contacts
- Contains: `Contacts.kt` (model + Repository), `ContactsScreen.kt` (browser UI)
- Key files: `Contacts.kt` (permission-gated ContentProvider access)

**app/src/main/java/com/gostupid/launcher/finance/:**
- Purpose: Market data (indices, watchlist, portfolio, headlines)
- Contains: `Markets.kt` (MarketsStore, Twelve Data API), `MarketsScreen.kt` (UI)
- Key files: `Markets.kt` (cached quotes, background refresh)

**app/src/main/java/com/gostupid/launcher/lock/:**
- Purpose: Custom lock screen overlay
- Contains: `LockData.kt` (LockState), `LockScreen.kt` (rich UI with markets, weather, music)
- Key files: `LockScreen.kt` (drag-to-unlock, quick actions)

**app/src/main/java/com/gostupid/launcher/maps/:**
- Purpose: Maps, navigation, transit (HERE + MapLibre)
- Contains: 9 files covering API client, models, map engine, UI panels, navigation logic
- Key files: `MapEngine.kt` (MapController), `Here.kt` (REST client), `NavHud.kt` (turn-by-turn), `MapsScreen.kt` (main UI)

**app/src/main/java/com/gostupid/launcher/messages/:**
- Purpose: SMS/MMS send/receive, conversation UI
- Contains: `MessagesScreen.kt`, `Sms.kt` (ContentProvider + receivers), `RespondViaMessageService.kt`
- Key files: `Sms.kt` (full SMS/MMS stack)

**app/src/main/java/com/gostupid/launcher/music/:**
- Purpose: Spotify integration (library, search, playback)
- Contains: `MusicScreen.kt` (main flow), `MusicStore.kt` (offline cache), `Player.kt` (App Remote), `Spotify.kt` (Web API + auth)
- Key files: `MusicScreen.kt` (775 lines, multi-screen), `Player.kt` (playback control)

**app/src/main/java/com/gostupid/launcher/phone/:**
- Purpose: Dialer, call log, in-call UI, Telecom integration
- Contains: `Calls.kt` (call log), `PhoneScreen.kt` (tabs), `InCallActivity.kt`, `GoInCallService.kt`
- Key files: `PhoneScreen.kt` (recents/contacts/keypad), `GoInCallService.kt` (system integration)

**app/src/main/java/com/gostupid/launcher/settings/:**
- Purpose: Settings screens (WiFi, Bluetooth, Mobile, Display, Markets)
- Contains: `SettingsScreen.kt`, `SettingsUi.kt` (shared components), `WifiScreen.kt`, `BluetoothScreen.kt`, `MobileScreen.kt`
- Key files: `SettingsUi.kt` (reusable rows), `SettingsScreen.kt` (main list)

**app/src/main/java/com/gostupid/launcher/system/:**
- Purpose: System control wrappers (radios, brightness, sound, theme)
- Contains: `Radios.kt` (Wifi, Bluetooth, Brightness, Sound, Airplane, MobileData, Torch), `SystemTheme.kt`
- Key files: `Radios.kt` (all radio controls), `SystemTheme.kt` (monochrome palette)

**app/src/main/java/com/gostupid/launcher/ui/:**
- Purpose: Shared UI primitives, theming, navigation
- Contains: `Common.kt` (GoTheme, Notice, ScreenChrome, SearchField, buttons), `Router.kt` (Route + Router)
- Key files: `Common.kt` (design system), `Router.kt` (navigation)

**app/src/testOs/...:**
- Purpose: Unit + screenshot tests (Robolectric + Roborazzi)
- Contains: Per-feature test files mirroring main structure
- Key files: `MapsLogicTest.kt` (comprehensive routing/navigation tests), `AppsScreenshotTest.kt` (Compose UI tests)

## Key File Locations

**Entry Points:**
- `app/src/main/java/com/gostupid/launcher/MainActivity.kt` — Single Activity, navigation root
- `app/src/main/java/com/gostupid/launcher/GoStupidApp.kt` — Application, screen-off receiver
- `app/src/main/AndroidManifest.xml` — Component declarations, permissions, intent filters

**Configuration:**
- `app/build.gradle.kts` — Build config, dependencies, signing
- `app/signing/gostupid-debug.keystore` — Fixed debug keystore
- `app/src/main/assets/map/gostupid-dark.json` — MapLibre style
- `app/src/main/res/xml/device_admin.xml` — Device admin policies

**Core Logic:**
- `app/src/main/java/com/gostupid/launcher/ui/Router.kt` — Cross-app navigation
- `app/src/main/java/com/gostupid/launcher/lock/LockData.kt` — Lock state
- `app/src/main/java/com/gostupid/launcher/Status.kt` — Live status (time, battery, network)
- `app/src/main/java/com/gostupid/launcher/ui/Common.kt` — Theme, Notice, ScreenChrome

**Feature Implementations:**
- Maps: `app/src/main/java/com/gostupid/launcher/maps/MapEngine.kt`, `Here.kt`, `NavHud.kt`
- Music: `app/src/main/java/com/gostupid/launcher/music/Player.kt`, `Spotify.kt`, `MusicStore.kt`
- Phone: `app/src/main/java/com/gostupid/launcher/phone/PhoneScreen.kt`, `GoInCallService.kt`
- Clock: `app/src/main/java/com/gostupid/launcher/clock/Alarms.kt`, `Timers.kt`
- Finance: `app/src/main/java/com/gostupid/launcher/finance/Markets.kt`
- System: `app/src/main/java/com/gostupid/launcher/system/Radios.kt`

**Testing:**
- `app/src/testOs/java/com/gostupid/launcher/maps/MapsLogicTest.kt` — Routing, navigation, voice tests
- `app/src/testOs/java/com/gostupid/launcher/apps/` — Home, Clock, Music logic + screenshot tests
- `app/src/testOs/java/com/gostupid/launcher/lock/` — Lock screen tests

## Naming Conventions

**Files:**
- PascalCase for Kotlin files: `MainActivity.kt`, `MapEngine.kt`, `SpotifyPlayer.kt`
- Screen composables: `{Feature}Screen.kt` (e.g., `MapsScreen.kt`, `PhoneScreen.kt`, `ClockScreen.kt`)
- Models/Data: Singular PascalCase: `Contact.kt`, `Route.kt`, `Alarm.kt`, `Quote.kt`
- Repositories/Stores: `{Domain}Store.kt` or `{Domain}Repository.kt` (e.g., `MarketsStore.kt`, `ContactsRepository` in `Contacts.kt`)
- UI components: Descriptive PascalCase: `SettingRow.kt` (in `SettingsUi.kt`), `RoundAction.kt` (in `Common.kt`)

**Directories:**
- Lowercase, feature-based: `camera/`, `clock/`, `contacts/`, `finance/`, `lock/`, `maps/`, `messages/`, `music/`, `phone/`, `settings/`, `system/`, `ui/`
- Test mirrors main: `apps/`, `lock/`, `maps/`

**Packages:**
- `com.gostupid.launcher.{feature}` for feature packages
- `com.gostupid.launcher.ui` for shared UI
- `com.gostupid.launcher.system` for platform wrappers

**Code:**
- Functions: camelCase (`rememberStatus`, `showRoutes`, `connect`)
- Properties: camelCase (`pending`, `locked`, `quotes`)
- Objects: PascalCase (`Router`, `LockState`, `Notice`, `SpotifyPlayer`)
- Enums: PascalCase with PascalCase cases (`Screen`, `PhoneTab`, `ClockTab`, `MusicTab`)
- Sealed interfaces: PascalCase (`Route`)
- Composables: PascalCase (`HomeScreen`, `LockScreen`, `GoMap`)
- Design tokens: `Colors`, `Type`, `Space` objects with PascalCase properties

## Where to Add New Code

**New Feature (e.g., Weather, Calendar):**
- Primary code: `app/src/main/java/com/gostupid/launcher/{feature}/`
  - Create `{Feature}Screen.kt` for main UI
  - Create `{Feature}.kt` or `{Feature}Store.kt` for data/logic
  - Add `Screen.{Feature}` to `Screen` enum in `MainActivity.kt:118`
  - Add case to `when (screen)` in `App` composable (`MainActivity.kt:167`)
  - Add to `BottomNav` if tab (`MainActivity.kt:254`) or `ToolsScreen` if tool (`HomeScreens.kt:28`)
- Tests: `app/src/testOs/java/com/gostupid/launcher/{feature}/`

**New Screen within Existing Feature:**
- Add `@Composable` function in existing `{Feature}Screen.kt` or new file in feature package
- Update parent screen's navigation (tab enum, `when` branch)

**New System Control (e.g., NFC, VPN):**
- Add class in `app/src/main/java/com/gostupid/launcher/system/Radios.kt`
- Add setting row in `SettingsScreen.kt` (`app/src/main/java/com/gostupid/launcher/Settings.kt`)
- Add permission to `AndroidManifest.xml` if needed

**New Map Layer / Map Feature:**
- Extend `MapController` in `MapEngine.kt` (`app/src/main/java/com/gostupid/launcher/maps/MapEngine.kt`)
- Add source/layer in `install()` method
- Use in `MapsScreen.kt` or `Panels.kt`

**New Music Source / Playback Feature:**
- Extend `SpotifyApi` in `Spotify.kt` (`app/src/main/java/com/gostupid/launcher/music/Spotify.kt`)
- Add cache key in `MusicCache` (`MusicStore.kt`)
- Add UI in `MusicScreen.kt` (library/search/playing tabs)

**Utilities / Shared Helpers:**
- UI primitives: `app/src/main/java/com/gostupid/launcher/ui/Common.kt`
- Compose helpers: `app/src/main/java/com/gostupid/launcher/ui/Common.kt` (e.g., `InnerBack`, `ScreenTitle`)
- Extensions: Add to relevant feature file or create `util/` package if cross-cutting

## Special Directories

**app/signing/:**
- Purpose: Fixed debug keystore for consistent signing
- Generated: No (checked in)
- Committed: Yes
- Critical: Spotify SHA-1 fingerprint must match; device-owner updates via `adb install -r` require same key

**app/libs/:**
- Purpose: Local AAR dependency (Spotify App Remote not on Maven)
- Generated: No (checked in)
- Committed: Yes
- Contains: `spotify-app-remote-release-0.8.0.aar`

**app/src/main/assets/map/:**
- Purpose: MapLibre style JSON (bundled for offline-first)
- Generated: No (designed externally)
- Committed: Yes
- File: `gostupid-dark.json` (monochrome style)

**app/screenshots/:**
- Purpose: Design reference screenshots (not packaged in APK)
- Generated: No (manual)
- Committed: Yes (documentation)

**.planning/codebase/:**
- Purpose: Codebase analysis documents (this file)
- Generated: Yes (by gsd-map-codebase)
- Committed: Yes

---

*Structure analysis: 2026-11-30*

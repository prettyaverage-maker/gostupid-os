---
version: 1.0
milestone: "LightOS v1"
created_at: 2026-11-30
scope: phase-1
---

# LightOS v1 — Requirements

**Milestone Goal:** Transform Gostupid Launcher into LightOS — a NothingOS-inspired, fully-featured system launcher with custom widgets, gesture navigation, redesigned lock screen, and complete quick settings panel.

**Scope:** Phase 1 — Foundation + Core LightOS Features

---

## Requirement Categories

### 🏠 Home Screen & Widget System

| ID | Requirement | Priority | Acceptance Criteria |
|----|-------------|----------|---------------------|
| **R-HOME-01** | Implement Glance-based widget system | P0 | Widgets render on home screen, persist positions/sizes across reboot |
| **R-HOME-02** | Step counter widget (NothingOS style) | P0 | Circular progress ring, daily goal config, Health Connect integration, updates every 15min |
| **R-HOME-03** | Finance widget (iPhone Stocks style) | P0 | Watchlist ticker, portfolio value, sparkline charts, tap-to-expand detail, Twelve Data API |
| **R-HOME-04** | Widget picker & customization UI | P0 | Long-press home → grid of available widgets, drag to place, resize handles, per-widget config sheet |
| **R-HOME-05** | Home screen layout persistence | P0 | Grid positions, widget sizes, configs saved to Room DB, restored on boot |
| **R-HOME-06** | Weather widget | P1 | Current conditions, 5-day forecast, location-aware, OpenWeatherMap or similar |
| **R-HOME-07** | Calendar/agenda widget | P1 | Next 3 events, tap opens Calendar app |
| **R-HOME-08** | Music now-playing widget | P1 | Album art, title/artist, play/pause/skip, Spotify App Remote integration |

### 👆 Gesture Navigation

| ID | Requirement | Priority | Acceptance Criteria |
|----|-------------|----------|---------------------|
| **R-GEST-01** | Swipe down from anywhere → Quick Settings | P0 | Works from any screen (home, apps, settings), 20dp edge exclusion for app content |
| **R-GEST-02** | Swipe up (quick) → Home | P0 | <300ms, >50dp velocity, interrupts any app |
| **R-GEST-03** | Swipe up and hold → Recent Apps (Overview) | P0 | 300-500ms hold, shows card carousel of recent tasks |
| **R-GEST-04** | Swipe from left/right edge → Back | P0 | System back gesture, 20dp edge zone, haptic feedback |
| **R-GEST-05** | Gesture conflict resolution | P0 | No conflicts with app scroll, horizontal pagers, maps pan |
| **R-GEST-06** | First-run gesture hints | P1 | Subtle indicators on first 3 launches, dismissible |

### 🔒 Lock Screen Redesign

| ID | Requirement | Priority | Acceptance Criteria |
|----|-------------|----------|---------------------|
| **R-LOCK-01** | True black background (`#000000`) | P0 | OLED-friendly, no gray elevation, always-on-display compatible |
| **R-LOCK-02** | Fingerprint unlock (BiometricPrompt) | P0 | Device credential fallback, auth dialog matches LightOS design |
| **R-LOCK-03** | PIN fallback with LightOS keypad | P0 | Matches LightOS Phone keypad design, haptic on keypress |
| **R-LOCK-04** | Quick actions: Camera, Flashlight, Wallet | P0 | Bottom shortcuts, long-press or swipe to activate |
| **R-LOCK-05** | Ambient/Always-On Display mode | P1 | Time, date, battery, notifications at <5% brightness, tap to wake |
| **R-LOCK-06** | Music controls on lock screen | P1 | Now playing, play/pause, next/prev, album art |
| **R-LOCK-07** | Notification preview (privacy-aware) | P1 | Show/hide content toggle in settings |

### ⚙️ Quick Settings / Swipe-Down Panel

| ID | Requirement | Priority | Acceptance Criteria |
|----|-------------|----------|---------------------|
| **R-QS-01** | Full LightOS monochrome theme | P0 | Zero LineageOS color accents, all tokens from GoTheme |
| **R-QS-02** | Airplane mode tile (functional) | P0 | Toggles cellular/WiFi/Bluetooth via `WRITE_SECURE_SETTINGS` |
| **R-QS-03** | Complete tile set: WiFi, BT, Mobile, Display, Sound, Battery, Storage | P0 | Each tile: icon, label, state, tap action, long-press → settings |
| **R-QS-04** | Media playback tile | P0 | Shows when music active, controls: play/pause, next, prev, source picker |
| **R-QS-05** | Tile edit/reorder mode | P0 | Long-press any tile → drag to reorder, add/remove from available pool |
| **R-QS-06** | Brightness slider + adaptive toggle | P0 | System brightness control, slider thumb matches LightOS design |
| **R-QS-07** | Quick settings header: time, date, battery %, user avatar | P0 | Live updates, matches LightOS mockup layout |

### 📱 System Completeness

| ID | Requirement | Priority | Acceptance Criteria |
|----|-------------|----------|---------------------|
| **R-SYS-01** | Airplane mode full radio toggle | P0 | Cellular + WiFi + Bluetooth off/on via privileged APIs |
| **R-SYS-02** | Default app handler (Home, Dialer, SMS, Browser, Assist) | P0 | `PackageManager` defaults set, persist across updates |
| **R-SYS-03** | Complete Settings app integration | P1 | All Android settings categories accessible from launcher Settings |
| **R-SYS-04** | Versioning & OTA readiness | P1 | `versionCode`/`versionName` scheme, changelog format, staged rollout config |
| **R-SYS-05** | Device admin policies | P0 | Lock screen enforcement, password quality, failed attempt wipe (configurable) |

### 🎨 LightOS Design System

| ID | Requirement | Priority | Acceptance Criteria |
|----|-------------|----------|---------------------|
| **R-DES-01** | Typography scale implementation | P0 | Space Grotesk (display/headlines), Geist (body), JetBrains Mono (labels/data) |
| **R-DES-02** | Color token system (Material3 ColorScheme) | P0 | Surface `#131313`, Primary `#FFFFFF`, all semantic tokens mapped |
| **R-DES-03** | Component library | P0 | Tool cards, keypad keys, scrubbers, toggles, chips, progress rings, bottom nav |
| **R-DES-04** | Motion specification | P0 | 75-150ms transitions, spring physics, active-state scale 0.95x, haptic feedback |
| **R-DES-05** | Iconography (Material Symbols Variable) | P0 | FILL/WEIGHT/GRADE/OPSZ axes used correctly |
| **R-DES-06** | Screen shells: `mobile_tab`, `mobile_stack`, `mobile_blank` | P0 | Consistent header, bottom nav, back handling per shell type |
| **R-DES-07** | Dark-only theme enforcement | P0 | No light theme, force dark on all system UI |
| **R-DES-08** | Apply design system to ALL existing screens | P0 | Phone, Messages, Notes, Maps, Camera, Music, Wallet, Settings, Clock, Calculator |

---

## Cross-Cutting Concerns

| Area | Requirement |
|------|-------------|
| **Performance** | 60fps on Nothing Phone (1), widget updates <16ms frame time |
| **Battery** | Widget updates batched via WorkManager (15min min interval), no wakelocks |
| **Privacy** | Health Connect permissions scoped, finance data cached locally, no analytics |
| **Accessibility** | TalkBack labels on all interactive elements, scalable text support |
| **Testing** | Roborazzi screenshot tests for all widgets, gesture detection unit tests, lock screen biometric test |

---

## Dependencies & Blockers

| Dependency | Status | Notes |
|------------|--------|-------|
| GoStupidOS build with `WRITE_SECURE_SETTINGS` | Required | Cannot test airplane mode, quick settings fully on stock Android |
| Health Connect API availability | Required | API 31+, user must grant permission |
| Twelve Data API key | Required | Already in codebase (`MarketsScreen.kt`) |
| Spotify App Remote AAR | Required | Local `app/libs/spotify-app-remote-release-0.8.0.aar` |
| MapLibre GL 13.8.0 | Existing | Already integrated |
| CameraX 1.4.2 | Existing | Already integrated |

---

## Definition of Done (Phase 1)

- [ ] All P0 requirements implemented and verified on device
- [ ] Design system applied to 100% of screens (no hardcoded colors/typography)
- [ ] Widget system: 3 widgets working (steps, finance, music), picker functional
- [ ] Gestures: all 4 navigations work without conflicts
- [ ] Lock screen: black BG, fingerprint, PIN, quick actions
- [ ] Quick settings: monochrome, all tiles functional, edit mode
- [ ] Build passes `./gradlew assembleRelease`, installs on Nothing Phone (1)
- [ ] Roborazzi baseline screenshots captured for all new UI
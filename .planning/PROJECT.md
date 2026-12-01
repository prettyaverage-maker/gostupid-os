---
last_updated: 2026-11-30
initialized_at: 2026-11-30
project_type: brownfield
---

# LightOS — Project Context

**Vision:** Transform Gostupid Launcher into **LightOS** — a NothingOS-inspired, fully-featured Android launcher for the Nothing Phone (1) running GoStupidOS, featuring monochrome design language, custom widgets, gesture navigation, and a complete system app suite.

**Target Device:** Nothing Phone (1) — `arm64-v8a`, Android 14/15 (API 34/35), GoStupidOS (LineageOS 24 derivative) with device owner privileges.

---

## Validated Requirements (Already Working)

*Inferred from codebase analysis — these features are production-ready in current `main`.*

### Core Launcher
- [x] **V-01** Single-Activity architecture (`MainActivity.kt`) with `NavState` enum routing 15+ screens
- [x] **V-02** 4-tab bottom navigation: Home → Tools → Notes → Settings
- [x] **V-03** Lock screen with PIN enforcement, camera shortcut, `DeviceAdminReceiver`
- [x] **V-04** Quick settings panel: WiFi, Bluetooth, brightness, sound, airplane mode, mobile data
- [x] **V-05** Status bar: time, network, battery with 2s live updates via coroutine
- [x] **V-06** Monochrome Material3 theme (`GoTheme`) — no accent color leakage

### Apps & Features
- [x] **V-07** Calculator (basic arithmetic)
- [x] **V-08** Clock — alarms, timers, stopwatch persisted via `SharedPreferences`
- [x] **V-09** Notes — create, edit, delete with local storage
- [x] **V-10** Camera — photo capture via CameraX, gallery viewer
- [x] **V-11** Maps — MapLibre GL 13.8.0, OpenFreeMap tiles, HERE API (routing/geocoding/transit), turn-by-turn nav
- [x] **V-12** Phone dialer — call, contacts, call log, favorites via `TelecomManager`
- [x] **V-13** Contacts browser — read/write via `ContactsContract`
- [x] **V-14** Messages — SMS/MMS send/receive, conversations via `SmsManager`
- [x] **V-15** Music — Spotify App Remote 0.8.0 (local AAR), PKCE auth, offline-first library cache
- [x] **V-16** Markets/Finance — Twelve Data API (indices, watchlist, holdings, headlines)
- [x] **V-17** Settings — WiFi, Bluetooth, Mobile, Display panels

### System Integration (requires GoStupidOS / device owner)
- [x] **V-18** Device admin lock screen enforcement
- [x] **V-19** Default Home, Dialer, SMS apps
- [x] **V-20** System settings control: `WRITE_SECURE_SETTINGS`, `NETWORK_AIRPLANE_MODE`, `MODIFY_PHONE_STATE`
- [x] **V-21** Monochrome system theme + black wallpaper enforcement

---

## Active Requirements (This Phase)

*From user direction — these define the scope for the current milestone.*

### A. Home Screen & Widgets (NothingOS-Inspired)
- [ ] **A-01** **Widget system** — resizable, configurable home screen widgets with persistence
- [ ] **A-02** **Step counter widget** — NothingOS-style circular progress ring with daily goal, integrates with Google Fit / Health Connect
- [ ] **A-03** **Finance widget** — iPhone Stocks-app style: watchlist ticker, portfolio value, sparkline charts, tap-to-expand
- [ ] **A-04** **Widget picker / customization UI** — long-press home → add widget, drag-resize, configure per-widget settings
- [ ] **A-05** **Home screen layout persistence** — grid positions, widget sizes, saved across reboots

### B. Gesture Navigation Overhaul
- [ ] **B-01** **Swipe down from anywhere** — opens quick settings / notification shade (not just status bar)
- [ ] **B-02** **Swipe up from bottom** — go home (quick flick)
- [ ] **B-03** **Swipe up and hold** — open recent apps card carousel (Overview/Recents)
- [ ] **B-04** **Swipe from left/right edge** — back navigation (system back gesture)
- [ ] **B-05** **Gesture hints / affordances** — subtle visual cues during first-run

### C. Lock Screen Redesign
- [ ] **C-01** **True black background** — `#000000` for OLED, always-on-display compatible
- [ ] **C-02** **Fingerprint unlock** — `BiometricPrompt` integration, fallback to PIN
- [ ] **C-03** **Custom quick actions** — camera, flashlight, wallet shortcuts on lock screen
- [ ] **C-04** **Ambient/always-on mode** — time, notifications, music controls at minimal brightness

### D. Quick Settings / Swipe-Down Menu
- [ ] **D-01** **Custom monochrome theme** — remove all LineageOS color accents, full `GoTheme` compliance
- [ ] **D-02** **Airplane mode tile** — functional toggle using `WRITE_SECURE_SETTINGS` / `NETWORK_AIRPLANE_MODE`
- [ ] **D-03** **Full settings suite access** — tiles for WiFi, Bluetooth, Mobile, Display, Sound, Battery, Storage
- [ ] **D-04** **Media playback tile** — now-playing controls when music active
- [ ] **D-05** **Edit/reorder tiles** — long-press to customize quick settings grid

### E. System Completeness
- [ ] **E-01** **Airplane mode** — full radio toggle (cellular, WiFi, Bluetooth) with system permission
- [ ] **E-02** **Complete Settings app** — all Android settings categories reachable from launcher
- [ ] **E-03** **Default app handling** — Home, Dialer, SMS, Browser, Assist defaults
- [ ] **E-04** **OTA/update readiness** — versioning, changelog, staged rollout support

### F. LightOS Design System Implementation
*Translate the provided HTML mockups into Compose implementations:*
- [ ] **F-01** **Typography scale** — Space Grotesk (display/headlines), Geist (body), JetBrains Mono (labels/data)
- [ ] **F-02** **Color tokens** — Material3 `ColorScheme` matching LightOS spec (surface `#131313`, primary `#ffffff`, etc.)
- [ ] **F-03** **Component library** — Tool cards, keypad keys, scrubbers, toggles, chips, progress rings
- [ ] **F-04** **Motion spec** — 75-150ms transitions, spring physics, active-state scale (0.95x)
- [ ] **F-05** **Iconography** — Material Symbols Outlined (variable font), FILL/WEIGHT/GRADE/OPSZ axes
- [ ] **F-06** **Screen shells** — `mobile_tab` (4-tab), `mobile_stack` (back-enabled), `mobile_blank` (fullscreen)

---

## Out of Scope (Future Milestones)

- [ ] Wallet / NFC payments (beyond mockup)
- [ ] Authenticator / 2FA TOTP generator (beyond mockup)
- [ ] Full Maps turn-by-turn voice guidance
- [ ] Camera RAW/DNG processing pipeline
- [ ] Offline-first music sync with Spotify
- [ ] Multi-language / RTL support
- [ ] Accessibility (TalkBack, switch access) audit
- [ ] Tablet / foldable layouts

---

## Success Criteria for This Milestone

| ID | Criterion | Verification |
|----|-----------|--------------|
| SC-01 | Widget system loads, persists, renders step counter + finance widgets | Manual test on device; `SharedPreferences` / Room persistence verified |
| SC-02 | All 4 gesture navigations work (swipe down, up, up-hold, edge) | Device test; no conflicts with system gestures |
| SC-03 | Lock screen is true black (`#000000`), fingerprint unlock works | Visual inspection; `BiometricPrompt` success callback |
| SC-04 | Quick settings fully monochrome, airplane mode toggles radios | Visual diff vs LightOS mockup; `Settings.Global` change confirmed |
| SC-05 | LightOS design tokens applied across all screens | Token audit: no hardcoded colors, all via `GoTheme` |
| SC-06 | Build passes, installs on Nothing Phone (1), runs as device owner | `./gradlew installDebug` + ADB verify |

---

## Key Constraints & Assumptions

| Constraint | Detail |
|------------|--------|
| **Target SDK** | API 35 (Android 15 preview), minSdk 31 |
| **Architecture** | Single Activity, Compose navigation via `NavState` enum (keep; don't migrate to Navigation Compose yet) |
| **Permissions** | Requires GoStupidOS build with `WRITE_SECURE_SETTINGS`, `NETWORK_AIRPLANE_MODE`, `MODIFY_PHONE_STATE` — cannot test fully on stock Android |
| **Build** | Gradle 8.7.3, AGP 8.7.3, Kotlin 2.2.10, Compose BOM 2024.12.01 |
| **Testing** | Robolectric (unit), Roborazzi (screenshot), device manual — no CI yet |
| **Design fidelity** | Match LightOS HTML mockups 1:1 for spacing, type scale, motion |
| **No breaking changes** | Existing apps (Maps, Music, Markets, Phone, Messages) must remain functional |

---

## Related Artifacts

- Codebase map: `.planning/codebase/` (STACK.md, ARCHITECTURE.md, STRUCTURE.md, CONVENTIONS.md, TESTING.md, INTEGRATIONS.md, CONCERNS.md)
- Design reference: LightOS HTML mockups (provided in onboarding)
- Requirements: This document → `{planning_root}/REQUIREMENTS.md` (to be created)
- Roadmap: `{planning_root}/ROADMAP.md` (to be created)
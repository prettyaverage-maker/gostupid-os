---
version: 1.0
milestone: "LightOS v1"
created_at: 2026-11-30
total_phases: 6
---

# LightOS v1 — Roadmap

> **Pivot, 2026-12-06.** The tab-and-widget roadmap below was superseded by the Together design
> (say-it line, what-needs-you card, tool names that open in place, halo around the camera hole).
> Current work is tracked per phase under `.planning/phases/`: 9 (Together + Halo), 10 (One OS),
> 11 (every page in the new look). The phases below are kept for history.

**Milestone Goal:** Transform Gostupid Launcher into LightOS — a NothingOS-inspired, fully-featured system launcher.

**Strategy:** Vertical slices — each phase delivers working, testable functionality. Design system (Phase 1) enables all subsequent phases.

---

## Phase Overview

| Phase | Name | Focus | Est. Effort | Dependencies |
|-------|------|-------|-------------|--------------|
| **1** | **Design System Foundation** | Tokens, typography, components, screen shells | 3-4 days | — |
| **2** | **Widget System Core** | Glance infrastructure, persistence, picker UI | 4-5 days | Phase 1 |
| **3** | **Widget Implementations** | Step counter, Finance, Music widgets | 3-4 days | Phase 2 |
| **4** | **Gesture Navigation** | 4 gestures, conflict resolution, hints | 3-4 days | Phase 1 |
| **5** | **Lock Screen Redesign** | Black BG, fingerprint, PIN, quick actions, AOD | 3-4 days | Phase 1 |
| **6** | **Quick Settings Overhaul** | Monochrome theme, all tiles, edit mode, media tile | 4-5 days | Phase 1 |

**Total Estimate: 20-26 days**

---

## Phase 1: Design System Foundation 🎨

**Goal:** Establish LightOS design language as code — tokens, components, screen shells — and apply to ALL existing screens.

### Deliverables
- `GoTheme.kt` — Material3 `ColorScheme`, `Typography`, `Shapes` matching LightOS spec
- `LightOSComponents.kt` — Reusable composables: `ToolCard`, `KeypadKey`, `Scrubber`, `Toggle`, `Chip`, `ProgressRing`, `BottomNav`
- `ScreenShells.kt` — `MobileTabShell`, `MobileStackShell`, `MobileBlankShell`
- Migration of all 15+ existing screens to design system

### Tasks
| Task | Description | Verification |
|------|-------------|--------------|
| 1.1 | Define color tokens in `GoTheme.kt` | No hardcoded colors in any screen |
| 1.2 | Define typography scale (Space Grotesk, Geist, JetBrains Mono) | Font audit passes |
| 1.3 | Define shape tokens (rounded corners, full-round) | Shape audit passes |
| 1.4 | Build component library (`LightOSComponents.kt`) | Each component has @Preview, Roborazzi test |
| 1.5 | Build screen shells (`ScreenShells.kt`) | All 3 shell types documented with previews |
| 1.6 | Migrate Phone screen | Matches LightOS Phone mockup 1:1 |
| 1.7 | Migrate Messages screen | Matches LightOS Messages mockup 1:1 |
| 1.8 | Migrate Tools/Notes screen | Matches LightOS Notes mockup 1:1 |
| 1.9 | Migrate Music screen | Matches LightOS Music mockup 1:1 |
| 1.10 | Migrate Maps screen | Matches LightOS Maps mockup 1:1 |
| 1.11 | Migrate Camera screen | Matches LightOS Camera mockup 1:1 |
| 1.12 | Migrate Wallet/Auth screen | Matches LightOS Wallet mockup 1:1 |
| 1.13 | Migrate Settings screens | Consistent with design system |
| 1.14 | Migrate Clock, Calculator, Markets | Consistent with design system |
| 1.15 | Capture Roborazzi baselines for all screens | Baselines committed |

### Success Criteria
- [ ] Zero hardcoded colors/typography in `app/src/main/java/com/gostupid/launcher/ui/**`
- [ ] All 15+ screens render with LightOS design tokens
- [ ] Roborazzi tests pass (new baselines)
- [ ] Device test: visual match to HTML mockups

---

## Phase 2: Widget System Core 📦

**Goal:** Glance-based widget infrastructure integrated into launcher — persistence, picker, host.

### Deliverables
- `WidgetHost.kt` — `AppWidgetHost` + `AppWidgetHostView` management
- `WidgetRepository.kt` — Room DB for widget positions, sizes, configs
- `WidgetPickerScreen.kt` — Long-press home → grid of available widgets
- `GlanceWidgetReceiver.kt` — Base receiver for all Glance widgets
- WorkManager schedule for widget updates

### Tasks
| Task | Description | Verification |
|------|-------------|--------------|
| 2.1 | Add Glance dependencies (`androidx.glance:glance-appwidget:1.1.0`) | Build passes |
| 2.2 | Create Room entity: `WidgetPlacement(id, widgetProvider, x, y, spanX, spanY, configJson)` | DAO tests pass |
| 2.3 | Implement `WidgetRepository` (CRUD + flow of placements) | Unit tests pass |
| 2.4 | Implement `WidgetHost` in `MainActivity` (bind on resume, update on change) | Widgets appear on home |
| 2.5 | Build `WidgetPickerScreen` (mobile_stack shell) | Opens on long-press, shows available widgets |
| 2.6 | Implement drag-to-place + resize handles | Touch handling works |
| 2.7 | Implement per-widget config sheet (bottom sheet) | Config persists to Room |
| 2.8 | Create base `GlanceWidgetReceiver` + `PreferencesGlanceStateDefinition` | Widget updates via WorkManager |
| 2.9 | Add WorkManager periodic work (15min min interval) | Updates fire reliably |
| 2.10 | Handle widget removal (long-press → remove) | Cleanup from Room + host |

### Success Criteria
- [ ] Empty widget host renders on home screen
- [ ] Long-press → picker → place widget → persists across reboot
- [ ] Resize handles work, config sheet saves
- [ ] WorkManager updates widget state every 15min
- [ ] No memory leaks (LeakCanary clean)

---

## Phase 3: Widget Implementations 📊

**Goal:** Three production widgets matching LightOS design language.

### Deliverables
- `StepCounterWidget` — Circular progress ring, Health Connect integration
- `FinanceWidget` — Watchlist ticker, portfolio value, sparkline, tap-to-expand
- `MusicWidget` — Now playing, album art, controls, Spotify App Remote

### Tasks
| Task | Description | Verification |
|------|-------------|--------------|
| 3.1 | **StepCounterWidget**: Glance layout with circular progress (Canvas) | Renders correctly at 2x2, 3x3, 4x4 |
| 3.2 | Health Connect integration: `StepsRecord`, daily aggregate query | Permission flow works, data displays |
| 3.3 | Step widget config: daily goal (5k/8k/10k/15k), unit (steps/km) | Config persists, updates ring |
| 3.4 | **FinanceWidget**: Glance layout with ticker + sparkline | Renders at 4x2, 4x3 |
| 3.5 | Twelve Data integration: cached quotes, 15min refresh via WorkManager | Rate limits respected, cache works |
| 3.6 | Finance widget config: watchlist symbols (max 5), portfolio holdings | Config persists, tap opens Markets screen |
| 3.7 | **MusicWidget**: Glance layout with album art, title, artist, controls | Renders at 4x2, 4x3 |
| 3.8 | Spotify App Remote state subscription for widget | Plays/pause/next works from widget |
| 3.9 | Music widget config: show/hide album art, compact mode | Config persists |
| 3.10 | Roborazzi tests for all 3 widgets at multiple sizes | Baselines captured |

### Success Criteria
- [ ] All 3 widgets render at multiple sizes without clipping
- [ ] Step counter: real Health Connect data, goal progress accurate
- [ ] Finance: live quotes (cached), sparkline renders, tap → Markets
- [ ] Music: Spotify state syncs, controls work, album art loads
- [ ] All configs persist across reboot

---

## Phase 4: Gesture Navigation 👆

**Goal:** Four system gestures working reliably without conflicts.

### Deliverables
- `GestureDetector.kt` — Custom gesture handling overlay
- `QuickSettingsGesture` — Swipe down from anywhere
- `HomeGesture` — Swipe up quick
- `OverviewGesture` — Swipe up and hold
- `BackGesture` — Edge swipe left/right

### Tasks
| Task | Description | Verification |
|------|-------------|--------------|
| 4.1 | Create full-screen gesture overlay (transparent, behind status/nav bars) | Intercepts touches correctly |
| 4.2 | Implement swipe down detection (velocity + distance thresholds) | Opens Quick Settings from any screen |
| 4.3 | Implement swipe up quick (home) | Returns to home, <300ms |
| 4.4 | Implement swipe up hold (overview) | Shows recent apps carousel |
| 4.5 | Implement edge swipe back (20dp zones) | System back, haptic feedback |
| 4.6 | Conflict resolution: exclude scrollable content, horizontal pagers, maps | No false positives in apps |
| 4.7 | Add gesture exclusion zones (keyboard, bottom sheets, fullscreen video) | Works in edge cases |
| 4.8 | First-run gesture hints (3 launches, dismissible) | Shows once, stored in preferences |
| 4.9 | Haptic feedback integration (VibrationEffect) | Feels responsive |
| 4.10 | Unit tests for gesture classification | 95%+ accuracy on test vectors |

### Success Criteria
- [ ] All 4 gestures work from home, apps, settings, lock screen
- [ ] No conflicts with RecyclerView scroll, ViewPager2, MapLibre pan
- [ ] Overview shows actual recent tasks (ActivityManager)
- [ ] Back gesture triggers system `onBackPressedDispatcher`
- [ ] Haptics feel crisp (light for edge, medium for home/overview)

---

## Phase 5: Lock Screen Redesign 🔒

**Goal:** True black OLED lock screen with fingerprint, PIN, quick actions, AOD.

### Deliverables
- `LockScreen.kt` — New Compose screen (replaces existing)
- `BiometricAuth.kt` — BiometricPrompt wrapper
- `PinKeypad.kt` — LightOS-styled PIN entry (reuses Phone keypad component)
- `LockScreenQuickActions.kt` — Camera, Flashlight, Wallet shortcuts
- `AmbientDisplay.kt` — AOD mode with minimal UI

### Tasks
| Task | Description | Verification |
|------|-------------|--------------|
| 5.1 | New `LockScreen` composable: true black (`Color.Black`), time/date large | OLED black verified (no gray) |
| 5.2 | `BiometricAuth`: `BiometricPrompt` with LightOS-styled dialog | Fingerprint unlocks, fallback to PIN |
| 5.3 | `PinKeypad`: reuse `KeypadKey` component, haptic on press | Matches LightOS Phone keypad |
| 5.4 | Quick actions: Camera (launch), Flashlight (toggle), Wallet (launch) | Long-press or swipe activates |
| 5.5 | Notification preview on lock screen (privacy toggle in settings) | Content hidden/shown per setting |
| 5.6 | Music controls on lock screen (when playing) | Album art, play/pause, next/prev |
| 5.7 | **AOD Mode**: `AmbientDisplay` — time, battery, notification icons at <5% brightness | Activates on proximity/doze, tap to wake |
| 5.8 | Device admin integration: lock screen timeout, failed attempt policy | Configurable in Settings |
| 5.9 | Transition animations: lock → home, lock → app | Smooth, no flicker |
| 5.10 | Roborazzi tests: lock screen states (locked, auth, AOD) | Baselines captured |

### Success Criteria
- [ ] Background is `#000000` (verified with pixel inspection)
- [ ] Fingerprint unlock works on device, falls back to PIN
- [ ] PIN keypad matches LightOS design, haptic feedback
- [ ] Quick actions launch correct apps/toggle flashlight
- [ ] AOD activates, shows time/battery/notifications, tap wakes
- [ ] Device admin policies enforced

---

## Phase 6: Quick Settings Overhaul ⚙️

**Goal:** Complete monochrome quick settings panel with all tiles, edit mode, media tile.

### Deliverables
- `QuickSettingsPanel.kt` — Full redesign (replaces existing)
- `QuickSettingsTile` components for each system toggle
- `TileEditMode.kt` — Drag-reorder, add/remove
- `MediaTile.kt` — Now playing with controls
- `BrightnessSlider.kt` — Custom slider matching design

### Tasks
| Task | Description | Verification |
|------|-------------|--------------|
| 6.1 | New `QuickSettingsPanel` composable (mobile_blank shell) | Matches LightOS mockup layout |
| 6.2 | Header: time, date, battery %, user avatar | Live updates, correct styling |
| 6.3 | **Tile: WiFi** — toggle, long-press → WiFi settings | State syncs, navigation works |
| 6.4 | **Tile: Bluetooth** — toggle, long-press → BT settings | State syncs, navigation works |
| 6.5 | **Tile: Mobile Data** — toggle, long-press → Mobile settings | Requires privileged permission |
| 6.6 | **Tile: Airplane Mode** — toggle all radios | Functional via `WRITE_SECURE_SETTINGS` |
| 6.7 | **Tile: Display** — toggle dark/light (no-op, dark only), long-press → Display settings | Navigates correctly |
| 6.8 | **Tile: Sound** — volume modes (silent/vibrate/ring), long-press → Sound settings | Cycles modes correctly |
| 6.9 | **Tile: Battery** — percentage, long-press → Battery settings | Shows accurate % |
| 6.10 | **Tile: Storage** — used/total, long-press → Storage settings | Accurate values |
| 6.11 | **Brightness Slider** — custom thumb, adaptive toggle | Controls system brightness |
| 6.12 | **Media Tile** — shows when music active, play/pause, next, prev, source | Spotify state syncs |
| 6.13 | **Edit Mode** — long-press any tile → drag reorder, add/remove from pool | Persists order across reboot |
| 6.14 | Swipe-down gesture integration (from Phase 4) | Opens panel from anywhere |
| 6.15 | Roborazzi tests: panel states (collapsed, expanded, edit mode) | Baselines captured |

### Success Criteria
- [ ] Zero LineageOS colors — all tokens from GoTheme
- [ ] All 10 tiles functional (state + navigation)
- [ ] Airplane mode actually toggles radios (on GoStupidOS)
- [ ] Brightness slider controls system brightness
- [ ] Media tile appears/disappears with playback
- [ ] Edit mode: drag-reorder persists, add/remove works
- [ ] Swipe-down from anywhere opens panel

---

## Cross-Phase Integration Points

| Integration | Phases | Notes |
|-------------|--------|-------|
| Design system → All phases | 1→2-6 | Phase 1 must complete first |
| Widget host → Home screen | 2→3 | Phase 2 enables Phase 3 |
| Gesture detector → Quick Settings | 4→6 | Phase 4 gesture opens Phase 6 panel |
| Gesture detector → Lock screen | 4→5 | Swipe down on lock → quick settings? |
| Biometric → Lock screen | 5 | Uses system BiometricPrompt |
| Media tile → Music widget | 3↔6 | Shared Spotify state |

---

## Risk Mitigation

| Risk | Impact | Mitigation |
|------|--------|------------|
| Glance widget API instability | High | Pin `glance-appwidget:1.1.0`, test on API 31-35 |
| Privileged permissions unavailable on test device | High | Develop on GoStupidOS device; mock `Settings.Global` for unit tests |
| Health Connect permission denied | Medium | Graceful empty state, clear permission rationale |
| Gesture conflicts with apps | High | Extensive exclusion zone testing, user-configurable sensitivity |
| Twelve Data API rate limits | Medium | Aggressive caching (15min), fallback to cached data |
| AOD not working on Nothing Phone (1) | Medium | Test early, fallback to simple screen-off clock |

### Phase 7: 1 Design System Foundation

**Goal:** [To be planned]
**Requirements**: TBD
**Depends on:** Phase 6
**Plans:** 0 plans

Plans:
- [ ] TBD (run /gsd-plan-phase 7 to break down)

---

## Milestone Exit Criteria

- [ ] All 6 phases complete with success criteria met
- [ ] Full regression test on Nothing Phone (1) running GoStupidOS
- [ ] Roborazzi baseline screenshots for all new UI (widgets, gestures, lock, QS)
- [ ] `./gradlew assembleRelease` produces signed APK
- [ ] Device owner install verified, all privileged features functional
- [ ] CHANGELOG.md updated with v1.0.0 release notes
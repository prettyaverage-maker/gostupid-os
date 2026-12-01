# Phase 1 Plan: Design System Foundation

**Milestone:** LightOS v1  
**Phase:** 1 — Design System Foundation 🎨  
**Estimated Effort:** 3-4 days  
**Dependencies:** None (foundation phase)

---

## Phase Goal

Establish LightOS design language as code — tokens, components, screen shells — and apply to ALL existing screens (23 screens across 4 tab + 19 sub-screens).

**Success Criteria:**
- [ ] Zero hardcoded colors/typography in `app/src/main/java/com/gostupid/launcher/ui/**`
- [ ] All 23 screens render with LightOS design tokens
- [ ] Roborazzi tests pass (new baselines captured)
- [ ] Device test: visual match to HTML mockups

---

## Task Breakdown

### Wave 0: Foundation (Sequential — Tracer Slice Prerequisites)

| Task ID | Task | Description | Acceptance Criteria | Verification |
|---------|------|-------------|---------------------|--------------|
| **1.1** | **Add Geist font** | Download Geist variable font (TTF), place in `app/src/main/res/font/geist.ttf` | Font loads in Compose preview | `@Preview` renders Geist text |
| **1.2** | **Create `GoTheme.kt`** | Material3 `ColorScheme`, `Typography`, `Shapes` + `GoTheme` composable replacing `Style.kt` + `Common.kt:GoTheme` | All tokens defined; `GoTheme` wraps `MaterialTheme` | Unit test: token resolution; Preview: theme applied |
| **1.3** | **Create `LightOSComponents.kt`** | 7 core components: `ToolCard`, `KeypadKey`, `Scrubber`, `Toggle`, `Chip`, `ProgressRing`, `BottomNav` + `@Preview` for each | Each component compiles, has preview, uses design tokens | `@Preview` renders; no hardcoded colors |
| **1.4** | **Create `ScreenShells.kt`** | 3 shells: `MobileTabShell`, `MobileStackShell`, `MobileBlankShell` + `@Preview` | Each shell compiles, has preview, handles status/nav bars | `@Preview` renders shell structure |
| **1.5** | **Update `Style.kt`** | Add Geist `FontFamily`; deprecate `Type`, `Colors`, `Space` objects (keep for migration compat) | Geist font loads; old objects marked `@Deprecated` | Build passes; deprecation warnings show migration targets |
| **1.6** | **Update `Common.kt`** | Replace `mono` ColorScheme with `GoTheme` tokens; deprecate `RoundAction`, `TileView`; enhance `PillButton`, `SearchField` | All components use `MaterialTheme.colorScheme.*` | Build passes; no `Colors.*` references in Common.kt |

---

### Wave 1: Tracer Slice (Sequential — End-to-End Validation)

| Task ID | Task | Description | Acceptance Criteria | Verification |
|---------|------|-------------|---------------------|--------------|
| **1.7** | **Migrate Home Screen** | `HomeScreen.kt` → `MobileTabShell` + `ToolCard` + `StatusBar` + `BottomNav` | Renders with design tokens; clock/date use `Typography.displayLarge`; tools use `ToolCard` | Roborazzi: `home.png` baseline matches mockup |
| **1.8** | **Migrate Settings Screen** | `SettingsScreen.kt` → `MobileTabShell` + `SettingRow` (new component) + sub-screen navigation | Renders with design tokens; rows use `Toggle`/`Chip`; sub-screens use `MobileStackShell` | Roborazzi: `settings.png`, `display.png` baselines match |

> **Tracer Gate:** Both screens must pass Roborazzi + device visual check before Wave 2 proceeds.

---

### Wave 2: Core Tab Screens (Parallelizable)

| Task ID | Task | Description | Acceptance Criteria | Verification | Depends On |
|---------|------|-------------|---------------------|--------------|------------|
| **1.9** | **Migrate Notes Screen** | `Notes.kt` → `MobileTabShell` + `BasicTextField` with design tokens | Full-screen editor; typography uses `bodyLarge` | Roborazzi: `notes.png` | 1.4, 1.6 |
| **1.10** | **Migrate Tools Screen** | `ToolsScreen.kt` → `MobileTabShell` + `ToolCard` grid | Scrollable tool list; consistent spacing | Roborazzi: `tools.png` | 1.3, 1.4 |
| **1.11** | **Migrate Phone Screen** | `PhoneScreen.kt` → `MobileBlankShell` + `KeypadKey` + tab bar (3 tabs: Recents/Contacts/Keypad) | Keypad uses `KeypadKey`; tabs use `Chip`; recents list uses `ToolCard` | Roborazzi: `phone-keypad.png`, `phone-recents.png` | 1.3, 1.4 |
| **1.12** | **Migrate Calculator Screen** | `Calculator.kt` → `MobileBlankShell` + `KeypadKey` grid | Display uses `Typography.displayLarge`; keys use `KeypadKey` | Roborazzi: `calculator.png` | 1.3, 1.4 |

---

### Wave 3: Complex Screens (Parallelizable in Pairs)

| Task ID | Task | Description | Acceptance Criteria | Verification | Depends On |
|---------|------|-------------|---------------------|--------------|------------|
| **1.13** | **Migrate Music Screen** | `MusicScreen.kt` → `MobileBlankShell` + `Scrubber` + `Toggle` + `Chip` + `MiniPlayer` + 4 tabs | Playing tab uses `Scrubber`; library tabs use `Chip`; mini-player uses `ProgressRing` | Roborazzi: `music-playing.png`, `music-library.png` | 1.3, 1.4 |
| **1.14** | **Migrate Maps Screen** | `MapsScreen.kt` → `MobileBlankShell` + `Chip` (explore/along) + Sheet overlays | Explore chips use `Chip`; place sheets use `MobileStackShell` pattern | Roborazzi: `maps-explore.png`, `maps-nav.png` | 1.3, 1.4 |
| **1.15** | **Migrate Camera Screen** | `CameraScreen.kt` → `MobileBlankShell` + custom controls (lens selector, exposure ladder, shutter) | Lens chips use `Chip`; exposure uses `Scrubber` variant; shutter uses `ProgressRing` | Roborazzi: `camera.png`, `camera-secure.png` | 1.3, 1.4 |
| **1.16** | **Migrate Lock Screen** | `LockScreen.kt` → `MobileBlankShell` (true black `#000000`) + `ProgressRing` (markets) + `KeypadKey` (PIN) | Background `#000000`; markets use `ProgressRing`; quick actions use `ToolCard` | Roborazzi: `lock.png`, `lock-pin.png`, `lock-aod.png` | 1.3, 1.4 |
| **1.17** | **Migrate Quick Settings** | `QuickPanel.kt` → `MobileBlankShell` + `Toggle` (tiles) + `Scrubber` (brightness) + spring animation | 8 tiles use `Toggle`; brightness uses `Scrubber`; panel springs open/closed | Roborazzi: `qs-collapsed.png`, `qs-expanded.png`, `qs-edit.png` | 1.3, 1.4 |

---

### Wave 4: Remaining Screens (Parallelizable)

| Task ID | Task | Description | Acceptance Criteria | Verification | Depends On |
|---------|------|-------------|---------------------|--------------|------------|
| **1.18** | **Migrate Messages Screen** | `MessagesScreen.kt` → `MobileBlankShell` + conversation list + thread | List uses `ToolCard`; thread uses `MobileStackShell` | Roborazzi: `messages.png` | 1.3, 1.4 |
| **1.19** | **Migrate Contacts Browser** | `ContactsBrowser.kt` → `MobileBlankShell` + search + list | Search uses `SearchField`; list uses `ToolCard` | Roborazzi: `contacts.png` | 1.3, 1.4 |
| **1.20** | **Migrate Markets Screen** | `MarketsScreen.kt` → `MobileBlankShell` + portfolio/watchlist/holdings editors | Sections use `Chip`; inputs use `SearchField` variant | Roborazzi: `markets.png` | 1.3, 1.4 |
| **1.21** | **Migrate Clock Screen** | `ClockScreen.kt` → `MobileBlankShell` + 3 tabs (Alarm/Timer/Stopwatch) + `NumberWheel` + `ProgressRing` | Timer/Stopwatch use `ProgressRing`; alarms use `MobileStackShell` for editor | Roborazzi: `clock-alarm.png`, `clock-timer.png`, `clock-stopwatch.png` | 1.3, 1.4 |
| **1.22** | **Migrate Display/Wifi/Bluetooth/Mobile Screens** | Settings sub-screens → `MobileStackShell` + `SettingRow`/`Toggle` | Consistent header; toggles use `Toggle` component | Roborazzi: `display.png`, `wifi.png`, `bluetooth.png`, `mobile.png` | 1.3, 1.4 |

---

### Wave 5: Verification & Baselines (Sequential)

| Task ID | Task | Description | Acceptance Criteria | Verification |
|---------|------|-------------|---------------------|--------------|
| **1.23** | **Extend ScreenshotTest.kt** | Add test cases for all 23 screens with navigation between them | All screens capturable via `captureRoboImage` | `./gradlew roborazziTest` passes |
| **1.24** | **Capture Roborazzi Baselines** | Run `./gradlew recordRoborazziDebug` to generate golden images | Baselines committed to `app/src/test/resources/screenshots/` | Git diff shows new PNGs |
| **1.25** | **Device Verification** | Install on Nothing Phone (1) running GoStupidOS; visual compare to HTML mockups | All screens match mockups; true black verified on OLED; haptics work | Manual sign-off |

---

## Dependency Graph

```
1.1 (Geist font)
    ↓
1.2 (GoTheme.kt) ← 1.5 (Style.kt update)
    ↓
1.3 (LightOSComponents.kt) ← 1.6 (Common.kt update)
    ↓
1.4 (ScreenShells.kt)
    ↓
┌─────────────────────────────────────────────────────────────┐
│  WAVE 1: TRACER SLICE (SEQUENTIAL)                          │
│  1.7 (Home) → 1.8 (Settings)                                │
│         ↓         ↓                                          │
│      ROBORAZZI GATE — MUST PASS                             │
└─────────────────────────────────────────────────────────────┘
    ↓
┌──────────────────┐  ┌──────────────────┐  ┌──────────────────┐
│   WAVE 2         │  │   WAVE 3         │  │   WAVE 4         │
│  (PARALLEL)      │  │  (PARALLEL PAIRS)│  │  (PARALLEL)      │
│ 1.9 Notes        │  │ 1.13 Music       │  │ 1.18 Messages    │
│ 1.10 Tools       │  │ 1.14 Maps        │  │ 1.19 Contacts    │
│ 1.11 Phone       │  │ 1.15 Camera      │  │ 1.20 Markets     │
│ 1.12 Calculator  │  │ 1.16 Lock        │  │ 1.21 Clock       │
│                  │  │ 1.17 QuickSettings│  │ 1.22 Sub-screens │
└──────────────────┘  └──────────────────┘  └──────────────────┘
    ↓                      ↓                      ↓
    └──────────────────────┴──────────────────────┘
                           ↓
              1.23 (ScreenshotTest) → 1.24 (Baselines) → 1.25 (Device)
```

---

## Parallelization Strategy

| Wave | Max Parallel Agents | Rationale |
|------|---------------------|-----------|
| 0 (Foundation) | 1 | Strict sequence — each task enables the next |
| 1 (Tracer) | 1 | End-to-end validation must be clean |
| 2 (Core Tabs) | 4 | Independent screens, same shell type |
| 3 (Complex) | 2-3 | Pair related screens (Music+Maps, Camera+Lock, QS alone) |
| 4 (Remaining) | 4 | Independent, lower complexity |
| 5 (Verification) | 1 | Sequential: test → baseline → device |

---

## Risk Mitigation

| Risk | Likelihood | Impact | Mitigation |
|------|------------|--------|------------|
| Geist font not found / license issue | Medium | High | Use Google Fonts download; fallback: extend Grotesk weights for body |
| ColorScheme migration misses tokens | High | Medium | Grep `Colors\.` and `Type\.` before Wave 1; audit after each screen |
| Roborazzi baseline drift (flaky tests) | Medium | Medium | Pin device config: `w412dp-h915dp-xxhdpi`, API 34, NATIVE graphics |
| High-complexity screens exceed estimate | Medium | High | Time-box each screen to 4hrs; escalate to simplify if needed |
| Maps/Camera native deps break Roborazzi | Low | High | Mock MapLibre/CameraX in screenshot tests; test on device for real |
| True black (`#000000`) not rendering on OLED | Low | High | Verify with pixel inspection; use `Color.Black` not `Color(0xFF000000)` |

---

## Verification Checklist Per Screen

For each migrated screen, verify:
- [ ] No `Colors.*` references (grep passes)
- [ ] No `Type.*` references (grep passes)
- [ ] No hardcoded `RoundedCornerShape(X.dp)` — uses `MaterialTheme.shapes.*`
- [ ] Uses appropriate shell (`MobileTabShell`, `MobileStackShell`, `MobileBlankShell`)
- [ ] Uses design system components (`ToolCard`, `KeypadKey`, `Toggle`, `Chip`, `Scrubber`, `ProgressRing`, `BottomNav`)
- [ ] `@Preview` renders without error
- [ ] Roborazzi capture matches baseline (after 1.24)
- [ ] Device test: visual match, touch targets ≥48dp, haptics on interactive elements

---

## Definition of Done (Phase 1)

- [ ] All 25 tasks complete with acceptance criteria met
- [ ] `GoTheme.kt`, `LightOSComponents.kt`, `ScreenShells.kt` created and documented
- [ ] All 23 screens migrated to design system
- [ ] Roborazzi baselines captured for all screens (23+ PNGs)
- [ ] Device verification passed on Nothing Phone (1) + GoStupidOS
- [ ] `./gradlew assembleRelease` produces signed APK
- [ ] CHANGELOG.md updated with Phase 1 changes

---

## Next Phase Handoff

Upon Phase 1 completion, Phase 2 (Widget System Core) can begin with:
- Design tokens stable and applied everywhere
- Component library available for widget UI
- Screen shells established for widget picker/config screens
- Roborazzi infrastructure proven for widget screenshot testing
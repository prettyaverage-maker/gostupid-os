# Phase 1 Patterns: Codebase Pattern Analysis

## Executive Summary

This document maps existing codebase patterns to the new LightOS design system components, providing a migration roadmap for the planner agent. It identifies reusable patterns, breaking changes needed, and file-by-file migration priority.

---

## 1. Current Theme System Analysis

### `Style.kt` — Current State
```kotlin
// Fonts: Space Grotesk (Grotesk), JetBrains Mono (Mono) — ALREADY PRESENT
// Colors: Hardcoded object with 7 values
// Type: 9 TextStyle definitions (clock, date, title, tool, row, body, value, label, big)
// Space: 3 spacing values (screen, toolGap, rowGap)
```

**What to Keep:**
- Font loading pattern with variable fonts (`variable()` function)
- FontFamily definitions (Grotesk, Mono) — extend with Geist
- Spacing constants (Space object) — align with design tokens

**What to Replace:**
- `Colors` object → Material3 `ColorScheme`
- `Type` object → Material3 `Typography`
- Hardcoded color values in components → `MaterialTheme.colorScheme.*`

### `Common.kt` — Current GoTheme
```kotlin
// mono ColorScheme with custom mapping
// GoTheme() composable wrapper
// Components: Notice, ScreenChrome, SearchField, RoundAction, PillButton
```

**What to Keep:**
- `GoTheme` composable pattern (wrap MaterialTheme)
- `ScreenChrome` for screen-scoped headers/back
- `Notice` toast system
- `SearchField` component (enhance with design tokens)
- `PillButton` component (enhance with design tokens)
- `shortTime` utility

**What to Replace:**
- `mono` ColorScheme → new `lightOsColorScheme`
- `RoundAction` → `KeypadKey` / `ToolCard` icon variant
- LocalTextSelectionColors override → handled by ColorScheme

---

## 2. Component Pattern Mapping

| New Component | Existing Analog | File | Migration Notes |
|--------------|----------------|------|-----------------|
| **ToolCard** | `ToolList` items (HomeScreens.kt:41-62) | HomeScreens.kt | Convert Text-based list items to Card with icon+label, consistent padding, ripple |
| **KeypadKey** | `Keypad` keys (PhoneScreen.kt:134-187) | PhoneScreen.kt | Extract circular key with digit+letters, long-press alternate, haptic feedback |
| **Scrubber** | `SeekBar` (MusicScreen.kt:636-664) | MusicScreen.kt | Extract horizontal drag + tap-to-seek, progress fill, thumb |
| **Toggle** | `TileView` (QuickPanel.kt:228-249), `Switch` (Settings.kt:147) | QuickPanel.kt, Settings.kt | Unified toggle with animated colors, switch/checkbox/chip variants |
| **Chip** | `Chip`/`QuickChip` (MapsScreen.kt:136-152, 572) | MapsScreen.kt | Icon+label, selected state, horizontal scroll support |
| **ProgressRing** | Timer/Stopwatch arcs (ClockScreen.kt:265-271), Lock markets | ClockScreen.kt, LockScreen.kt | Circular progress with configurable stroke, gap, animation |
| **BottomNav** | `BottomNav` (MainActivity.kt:253-268) | MainActivity.kt | 4 tabs, labeled, active color from ColorScheme |
| **ScreenShells** | Implicit in MainActivity.kt `when (screen)` | MainActivity.kt | Extract 3 shell patterns from current rendering logic |

### Reusable Utility Components (Keep & Enhance)
| Component | File | Enhancement |
|-----------|------|-------------|
| `PillButton` | Common.kt | Use ColorScheme tokens, add size variants |
| `SearchField` | Common.kt | Use ColorScheme, add leading/trailing icon slots |
| `ScreenChrome` | Common.kt | Integrate with MobileStackShell |
| `NumberWheel` | ClockScreen.kt | Keep for Clock (specialized) |
| `Switch` | Settings.kt (imported) | Replace with Toggle component |

---

## 3. Screen Structure Analysis

### Navigation Architecture
- **Single Activity**: `MainActivity` with `NavState` enum (`Screen` enum in Tools.kt)
- **4 Tab Screens**: Home, Tools, Notes, Settings (isTab=true)
- **19 Sub-screens**: Push onto stack, show SubScreenBar with back button
- **Immersive Screens**: Maps, Camera, Lock, QS — full-screen, hide status/nav bars

### Screen Categories by Shell Type

#### MobileTabShell (4 screens)
| Screen | File | Current Pattern |
|--------|------|-----------------|
| Home | HomeScreens.kt:22-31 | Column with clock, date, ToolList |
| Tools | HomeScreens.kt:34-38 | Scrollable Column with ToolList |
| Notes | Notes.kt | BasicTextField full-screen |
| Settings | Settings.kt:39-72 | Scrollable Column with SettingRow |

**Common Pattern:** Column → StatusBar (optional) → Content → BottomNav

#### MobileStackShell (6+ screens)
| Screen | File | Current Pattern |
|--------|------|-----------------|
| Display | Settings.kt:86-118 | Column with centered content + SettingRow |
| Wifi | WifiScreen.kt | (Need to check) |
| Bluetooth | BluetoothScreen.kt | (Need to check) |
| Mobile | MobileScreen.kt | (Need to check) |
| Clock Alarm Editor | ClockScreen.kt:112-129 | Column with NumberWheel + day chips |
| Markets Editor | MarketsScreen.kt | Column with Sections + Fields |

**Common Pattern:** SubScreenBar (back + title + battery) → Content (scrollable)

#### MobileBlankShell (13+ screens)
| Screen | File | Current Pattern |
|--------|------|-----------------|
| Phone | PhoneScreen.kt | Tab bar + 3 tab views (Recents/Contacts/Keypad) |
| Messages | MessagesScreen.kt | (Need to check) |
| Music | MusicScreen.kt | Tab bar + 4 tabs + MiniPlayer |
| Maps | MapsScreen.kt | MapLibre + state-driven overlays |
| Camera | CameraScreen.kt | CameraX PreviewView + custom chrome |
| Lock | LockScreen.kt | Box with drag gesture + content sections |
| QuickSettings | QuickPanel.kt | Animated panel + tiles + brightness slider |
| Calculator | Calculator.kt | Column with display + keypad grid |
| Clock | ClockScreen.kt | Tab bar + 3 tabs (Alarm/Timer/Stopwatch) |
| Markets | MarketsScreen.kt | Scrollable editor with sections |
| Contacts | ContactsBrowser.kt | (Need to check) |
| Camera (secure) | CameraScreen.kt | Same as Camera but roll hidden |
| Clock Playing | ClockScreen.kt | Full-screen timer/stopwatch views |

**Common Pattern:** Full-screen Box, custom header (or none), immersive by default

---

## 4. Screen Migration Complexity Assessment

### Low Complexity (1-2 days each)
| Screen | Reason |
|--------|--------|
| Home | Simple Column, ToolList → ToolCard |
| Tools | Simple scrollable Column, ToolList → ToolCard |
| Notes | Single BasicTextField, minimal UI |
| Calculator | Display + keypad grid, self-contained |
| Display | Simple Column with SettingRow |
| Wifi/Bluetooth/Mobile | Simple SettingRow lists |
| Contacts | Browser pattern, likely simple list |

### Medium Complexity (2-3 days each)
| Screen | Reason |
|--------|--------|
| Settings | Multiple SettingRow types, sub-screen navigation |
| Markets | Editor with portfolio, watchlist, holdings, forms |
| Clock | 3 tabs, NumberWheel, Timer/Stopwatch arcs, Alarm editor |
| Contacts Browser | Search, list, detail |
| Messages | Conversation list + thread view |

### High Complexity (3-5 days each)
| Screen | Reason |
|--------|--------|
| Phone | 3 tabs (Recents list, Contacts browser, Keypad), dialer integration |
| Music | 4 tabs, Spotify integration, MiniPlayer, SourceView, Search, PlayingTab |
| Maps | MapLibre integration, 7 map states, navigation, search, places |
| Camera | CameraX, custom chrome, exposure ladder, lens selector, photo roll |
| Lock | Drag gesture, markets/weather/music integration, quick actions, biometric |
| QuickSettings | Animated panel, 8 tiles, brightness slider, drag gesture, spring animation |

---

## 5. Breaking Changes Required

### 1. Theme System (GoTheme.kt → Style.kt merge)
- **Change**: Consolidate `Style.kt` + `Common.kt:GoTheme` → single `GoTheme.kt`
- **Impact**: All 23 screens import GoTheme
- **Migration**: Update imports, replace `Colors.*` → `MaterialTheme.colorScheme.*`, `Type.*` → `MaterialTheme.typography.*`

### 2. Color References
```bash
# Grep pattern to find all usages:
grep -r "Colors\." app/src/main/java --include="*.kt" | wc -l
# Expected: 100+ references across all screens
```

### 3. Typography References
```bash
grep -r "Type\." app/src/main/java --include="*.kt" | wc -l
# Expected: 200+ references
```

### 4. Shape References
- Hardcoded `RoundedCornerShape(X.dp)` → `MaterialTheme.shapes.*` or new shape tokens

### 5. Component Replacements
| Old | New | Files Affected |
|-----|-----|----------------|
| `RoundAction` | `KeypadKey` / `ToolCard` | LockScreen, PhoneScreen |
| `TileView` | `Toggle` / `QuickSettingsTile` | QuickPanel |
| `Switch` | `Toggle` | Settings, Clock |
| `Chip`/`QuickChip` | `Chip` | Maps |
| `SeekBar` | `Scrubber` | Music |
| `BottomNav` | `BottomNav` (enhanced) | MainActivity |

---

## 6. File-by-File Migration Priority Order

### Phase 1A: Foundation (Week 1)
1. **Create `GoTheme.kt`** — New ColorScheme, Typography, Shapes, GoTheme composable
2. **Create `LightOSComponents.kt`** — 7 core components with @Preview
3. **Create `ScreenShells.kt`** — 3 shells with @Preview
4. **Update `Style.kt`** — Add Geist font, deprecate Type/Colors/Space
5. **Update `Common.kt`** — Use new tokens, deprecate old components

### Phase 1B: Tracer Slice (Week 1-2)
6. **HomeScreen.kt** → MobileTabShell + ToolCard + StatusBar + BottomNav
7. **SettingsScreen.kt** → MobileTabShell + SettingRow (new component)

### Phase 1C: Wave 1 — Core Tab Screens (Week 2)
8. **Notes.kt** → MobileTabShell
9. **ToolsScreen.kt** → MobileTabShell
10. **PhoneScreen.kt** → MobileBlankShell + KeypadKey + tabs
11. **Calculator.kt** → MobileBlankShell

### Phase 1D: Wave 2 — Complex Screens (Week 2-3)
12. **MusicScreen.kt** → MobileBlankShell + Scrubber + Toggle + Chip + MiniPlayer
13. **MapsScreen.kt** → MobileBlankShell + Chip + Sheet overlays
14. **CameraScreen.kt** → MobileBlankShell + custom controls
15. **LockScreen.kt** → MobileBlankShell (true black) + ProgressRing + KeypadKey
16. **QuickPanel.kt** → MobileBlankShell + Toggle + Slider

### Phase 1E: Wave 3 — Remaining Screens (Week 3)
17. **MessagesScreen.kt**
18. **ContactsBrowser.kt**
19. **MarketsScreen.kt**
20. **ClockScreen.kt**
21. **DisplayScreen.kt** (in Settings.kt)
22. **WifiScreen.kt**
23. **BluetoothScreen.kt**
24. **MobileScreen.kt**

### Phase 1F: Testing & Baselines (Week 3-4)
25. **Extend ScreenshotTest.kt** for all 23 screens
26. **Capture Roborazzi baselines** — `./gradlew recordRoborazziDebug`
27. **Device verification** on Nothing Phone (1)

---

## 7. Reusable Patterns to Leverage

### State Management Pattern
```kotlin
// Used throughout: remember + mutableStateOf + LaunchedEffect for side effects
var state by remember { mutableStateOf(initial) }
LaunchedEffect(key) { while(true) { update(); delay(interval) } }
```
**Keep** — Works well with Compose, aligns with design system.

### Repository Pattern
```kotlin
// MarketsStore, AlarmStore, TimerState, Stopwatch
class Store(context: Context) { 
    var data by mutableStateOf(initial) 
    fun refresh() { ... }
    fun save(item) { ... }
}
```
**Keep** — Clean separation, testable.

### Router Pattern
```kotlin
// MainActivity.kt: Router.go(Route.Dial(number))
// Route sealed class with data classes
```
**Keep** — Type-safe navigation.

### CompositionLocal for Screen Chrome
```kotlin
// Common.kt: LocalChrome provides ScreenChrome
// Screens set title/back via DisposableEffect
```
**Enhance** — Integrate with MobileStackShell header.

### Immersive Mode via CompositionLocal
```kotlin
// MainActivity.kt: LocalImmersive provides (Boolean) -> Unit
// MapsScreen, CameraScreen call setImmersive(true)
```
**Keep** — Clean full-screen handling.

---

## 8. Testing Patterns

### Roborazzi Screenshot Test Pattern
```kotlin
// ScreenshotTest.kt
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class ScreenshotTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    
    private fun capture(name: String) = compose.onRoot().captureRoboImage("screenshots/$name.png")
    
    @Test fun screens() { ... }
}
```

### Unit Test Pattern (Robolectric)
```kotlin
// ClockTest.kt, MapsLogicTest.kt
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LogicTest {
    @Test fun testSomething() { ... }
}
```

---

## 9. Dependencies & Resources Status

| Resource | Status | Action |
|----------|--------|--------|
| Space Grotesk | ✅ `res/font/space_grotesk.ttf` | Use as-is |
| JetBrains Mono | ✅ `res/font/jetbrains_mono.ttf` | Use as-is |
| Geist | ❌ Missing | Download variable font, add to `res/font/` |
| Material Symbols Variable | ⚠️ Via `material-icons-extended` | Verify variable font support; may need custom font |
| Compose BOM 2024.12.01 | ✅ In build.gradle.kts | Use Material3 APIs |
| Roborazzi 1.32.2 | ✅ In build.gradle.kts | Extend test coverage |
| CameraX 1.4.2 | ✅ In build.gradle.kts | Keep for Camera |
| MapLibre 13.8.0 | ✅ In build.gradle.kts | Keep for Maps |
| Spotify App Remote 0.8.0 | ✅ Local AAR | Keep for Music |

---

## 10. Summary for Planner

**Key Insights:**
1. **Typography**: 2/3 fonts present, need Geist
2. **Colors**: Hardcoded everywhere → systematic ColorScheme migration needed
3. **Components**: 7 new components map to existing patterns (extract + enhance)
4. **Shells**: 3 shell types emerge from current rendering logic
5. **Migration Order**: Tracer-first (Home + Settings) → Wave parallelization
6. **Testing**: Roborazzi infrastructure exists, needs 23 screen coverage
7. **Risk**: High-complexity screens (Maps, Camera, Music, Lock, QS) need careful sequencing

**Recommended Planner Output:**
- 25-30 tasks with clear dependencies
- Tracer slice defined (Home + Settings)
- 3-4 execution waves with parallelizable tasks
- Roborazzi baseline capture as final verification gate
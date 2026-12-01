# Phase 1 Research: Design System Foundation

## Executive Summary

This research documents the technical approach for implementing the LightOS design system across all 15+ existing screens in the Gostupid Launcher codebase. The goal is to establish Material3-based design tokens (ColorScheme, Typography, Shapes), build a reusable component library, create three screen shells, and migrate all screens with Roborazzi baselines.

---

## 1. Typography System

### Current State
- **Space Grotesk** (variable font) — already in `res/font/space_grotesk.ttf`, used for display/headlines via `Grotesk` FontFamily in `Style.kt`
- **JetBrains Mono** (variable font) — already in `res/font/jetbrains_mono.ttf`, used for labels/data via `Mono` FontFamily in `Style.kt`
- **Geist** — NOT yet added (required for body text per LightOS spec)

### LightOS Typography Scale (from HTML mockups)

| Role | Font | Weight | Size | Line Height | Letter Spacing |
|------|------|--------|------|-------------|----------------|
| Display Large (Clock) | Space Grotesk | Medium | 64-72sp | 64-72sp | -0.04em |
| Display Medium (Time) | Space Grotesk | Medium | 44-56sp | 44-56sp | -0.02em |
| Headline (Titles) | Space Grotesk | Medium | 24-28sp | auto | -0.02em |
| Body Large | Geist | Regular | 17sp | 26sp | 0 |
| Body Medium | Geist | Regular | 15sp | 24sp | 0 |
| Body Small | Geist | Regular | 13sp | 20sp | 0 |
| Label Large | JetBrains Mono | SemiBold | 12sp | auto | 0.12em |
| Label Medium | JetBrains Mono | Medium | 11sp | auto | 0.08-0.12em |
| Label Small | JetBrains Mono | Medium | 9-10sp | auto | 0.08-0.12em |
| Data/Monospace | JetBrains Mono | Regular/Medium | 11-13sp | auto | 0.08-0.12em |

### Implementation Approach

**Add Geist font:**
```kotlin
// In Style.kt - add Geist variable font
val Geist = FontFamily(
    variable(R.font.geist, 400),
    variable(R.font.geist, 500),
    variable(R.font.geist, 600),
)
```

**Material3 Typography mapping in GoTheme.kt:**
```kotlin
val lightOsTypography = Typography(
    displayLarge = TextStyle(fontFamily = Grotesk, fontWeight = FontWeight.Medium, fontSize = 64.sp, lineHeight = 64.sp, letterSpacing = (-0.04).em),
    displayMedium = TextStyle(fontFamily = Grotesk, fontWeight = FontWeight.Medium, fontSize = 44.sp, lineHeight = 44.sp, letterSpacing = (-0.02).em),
    displaySmall = TextStyle(fontFamily = Grotesk, fontWeight = FontWeight.Medium, fontSize = 28.sp, letterSpacing = (-0.02).em),
    headlineLarge = TextStyle(fontFamily = Grotesk, fontWeight = FontWeight.Medium, fontSize = 28.sp, letterSpacing = (-0.02).em),
    headlineMedium = TextStyle(fontFamily = Grotesk, fontWeight = FontWeight.Medium, fontSize = 24.sp, letterSpacing = (-0.02).em),
    titleLarge = TextStyle(fontFamily = Grotesk, fontWeight = FontWeight.Medium, fontSize = 22.sp, letterSpacing = (-0.01).em),
    titleMedium = TextStyle(fontFamily = Geist, fontWeight = FontWeight.Medium, fontSize = 17.sp, lineHeight = 26.sp),
    titleSmall = TextStyle(fontFamily = Geist, fontWeight = FontWeight.Medium, fontSize = 15.sp, lineHeight = 24.sp),
    bodyLarge = TextStyle(fontFamily = Geist, fontWeight = FontWeight.Normal, fontSize = 17.sp, lineHeight = 26.sp),
    bodyMedium = TextStyle(fontFamily = Geist, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 24.sp),
    bodySmall = TextStyle(fontFamily = Geist, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 20.sp),
    labelLarge = TextStyle(fontFamily = Mono, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, letterSpacing = 0.12.em),
    labelMedium = TextStyle(fontFamily = Mono, fontWeight = FontWeight.Medium, fontSize = 11.sp, letterSpacing = 0.12.em),
    labelSmall = TextStyle(fontFamily = Mono, fontWeight = FontWeight.Medium, fontSize = 9.sp, letterSpacing = 0.12.em),
)
```

**Migration:** Replace all `Type.*` usages with `MaterialTheme.typography.*` equivalents. The current `Type` object in `Style.kt` will be deprecated.

---

## 2. Color System

### Current State
- Defined in `Style.kt:Colors` object with hardcoded values
- Material3 `darkColorScheme` in `Common.kt:mono` with custom mapping
- Surface: `#121414`, Background: `#000000` (Colors.background)
- Primary (text): `#E3E2E2` (Colors.text)

### LightOS Color Spec (from HTML mockups)

| Semantic Role | LightOS Value | Material3 Token |
|--------------|--------------|----------------|
| True Black (Lock/OLED) | `#000000` | `surface` / `background` (lock screen) |
| Surface Dark | `#131313` | `surface` |
| Surface Variant | `#1B1C1C` | `surfaceVariant` |
| Surface Container | `#292A2A` | `surfaceContainer` |
| Primary (White) | `#FFFFFF` | `primary` / `onSurface` |
| On Primary | `#000000` | `onPrimary` |
| Secondary Text | `#C8C6C5` | `onSurfaceVariant` |
| Muted Text | `#808080` | `outline` |
| Faint Text | `#666666` | `outlineVariant` |
| Border/Outline | `#5A5A5A` | `outline` |
| Border Subtle | `#343535` | `outlineVariant` |
| Error | `#FFB4AB` | `error` |

### Implementation Approach

**New ColorScheme in GoTheme.kt:**
```kotlin
private val lightOsColorScheme = darkColorScheme(
    primary = Color.White,           // #FFFFFF
    onPrimary = Color.Black,         // #000000
    primaryContainer = Color(0xFF292A2A), // surfaceContainer
    onPrimaryContainer = Color.White,
    secondary = Color(0xFFC8C6C5),   // onSurfaceVariant
    onSecondary = Color.Black,
    secondaryContainer = Color(0xFF1B1C1C), // surfaceVariant
    onSecondaryContainer = Color.White,
    tertiary = Color(0xFFC8C6C5),
    onTertiary = Color.Black,
    background = Color(0xFF131313),  // surface
    onBackground = Color.White,
    surface = Color(0xFF131313),     // surface
    onSurface = Color.White,
    surfaceVariant = Color(0xFF1B1C1C),
    onSurfaceVariant = Color(0xFFC8C6C5),
    surfaceContainer = Color(0xFF292A2A),
    surfaceContainerHigh = Color(0xFF383939),
    surfaceTint = Color.Transparent,
    outline = Color(0xFF5A5A5A),
    outlineVariant = Color(0xFF343535),
    error = Color(0xFFFFB4AB),
    onError = Color.Black,
)
```

**Lock Screen True Black Override:**
```kotlin
// In LockScreen.kt - use CompositionLocal to override background
val lockScreenColorScheme = lightOsColorScheme.copy(background = Color.Black, surface = Color.Black)
```

**Migration:** Replace all `Colors.*` references with `MaterialTheme.colorScheme.*` equivalents.

---

## 3. Shape System

### Current State
- Ad-hoc `RoundedCornerShape` values scattered: 4dp, 6dp, 8dp, 10dp, 12dp, 50dp (full round), CircleShape
- No systematic shape scale

### LightOS Shape Scale

| Token | Value | Usage |
|-------|-------|-------|
| Extra Small | 4dp | Chips, small buttons |
| Small | 8dp | Text fields, search bars |
| Medium | 12dp | Cards, tiles, sheets |
| Large | 16dp | Modal sheets, large cards |
| Extra Large | 28dp | Full-screen containers |
| Full Round | 50% (CircleShape) | FABs, round buttons, avatar |
| Pill | 50dp | Pill buttons, tabs |

### Material3 Shapes Mapping
```kotlin
val lightOsShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(28.dp),
    // Custom additions via CompositionLocal
)
```

---

## 4. Component Library

### Required Components (from ROADMAP.md)

| Component | Source Reference | Key Features |
|-----------|-----------------|--------------|
| **ToolCard** | HomeScreens.kt `ToolList`, PhoneScreen tab bar | Text-based card, tappable, icon + label |
| **KeypadKey** | PhoneScreen.kt `Keypad` | Circular, digit + letters, long-press alternate, haptic |
| **Scrubber** | MusicScreen.kt `SeekBar` | Horizontal drag, tap-to-seek, progress fill |
| **Toggle** | QuickPanel.kt `TileView`, ClockScreen `Switch` | Animated color transition, thumb, track |
| **Chip** | MapsScreen.kt `Chip`/`QuickChip` | Icon + label, selected state, horizontal scroll |
| **ProgressRing** | LockScreen markets, Clock timer/stopwatch | Circular progress, configurable stroke |
| **BottomNav** | MainActivity.kt `BottomNav` | 4 tabs, labeled, active indicator |

### Existing Reusable Components (to refactor)

| Current | File | Becomes |
|---------|------|---------|
| `RoundAction` | Common.kt | `KeypadKey` variant / `ToolCard` icon |
| `PillButton` | Common.kt | `PillButton` (keep, enhance) |
| `SearchField` | Common.kt | `SearchField` (keep, enhance) |
| `TileView` | QuickPanel.kt | `Toggle` / `QuickSettingsTile` |
| `Switch` | Settings.kt (imported) | `Toggle` |
| `NumberWheel` | ClockScreen.kt | `NumberWheel` (keep for Clock) |
| `ScreenChrome` | Common.kt | Screen shell header |

### Implementation Approach

**File: `LightOSComponents.kt`**
```kotlin
@Composable
fun ToolCard(
    label: String,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    style: ToolCardStyle = ToolCardStyle.Primary,
) { ... }

@Composable
fun KeypadKey(
    digit: Char,
    letters: String = "",
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    style: KeypadKeyStyle = KeypadKeyStyle.Default,
) { ... }

@Composable
fun Scrubber(
    progress: Float, // 0..1
    onProgressChange: (Float) -> Unit,
    onSeekStart: () -> Unit = {},
    onSeekEnd: () -> Unit = {},
    modifier: Modifier = Modifier,
) { ... }

@Composable
fun Toggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    style: ToggleStyle = ToggleStyle.Switch, // Switch, Checkbox, Chip
) { ... }

@Composable
fun Chip(
    label: String,
    icon: ImageVector? = null,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) { ... }

@Composable
fun ProgressRing(
    progress: Float, // 0..1
    strokeWidth: Dp = 4.dp,
    size: Dp = 48.dp,
    modifier: Modifier = Modifier,
    trackColor: Color = MaterialTheme.colorScheme.outlineVariant,
    progressColor: Color = MaterialTheme.colorScheme.primary,
) { ... }

@Composable
fun BottomNav(
    items: List<BottomNavItem>,
    selectedIndex: Int,
    onItemClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
) { ... }
```

---

## 5. Screen Shells

### Three Shell Types

| Shell | Screens | Structure |
|-------|---------|-----------|
| **MobileTabShell** | Home, Tools, Notes, Settings | Top: StatusBar (optional), Content, Bottom: BottomNav |
| **MobileStackShell** | Settings sub-screens, Notes detail | Top: SubScreenBar (back + title + battery), Content |
| **MobileBlankShell** | Phone, Maps, Camera, Lock, QS, Music, Calculator, Clock, Markets, Display, Wifi, Bluetooth, Mobile | Full-screen, custom header (or none), immersive |

### Implementation Approach

**File: `ScreenShells.kt`**
```kotlin
@Composable
fun MobileTabShell(
    currentTab: Screen,
    onTabSelect: (Screen) -> Unit,
    status: Status,
    content: @Composable () -> Unit,
) {
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        StatusBar(status)
        Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = Space.screen)) {
            content()
        }
        BottomNav(current = currentTab, onSelect = onTabSelect)
    }
}

@Composable
fun MobileStackShell(
    title: String,
    battery: String,
    onBack: () -> Unit,
    content: @Composable () -> Unit,
) {
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        SubScreenBar(title, battery, onBack)
        Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = Space.screen)) {
            content()
        }
    }
}

@Composable
fun MobileBlankShell(
    header: (@Composable () -> Unit)? = null,
    immersive: Boolean = true,
    content: @Composable () -> Unit,
) {
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        if (immersive) {
            content()
        } else {
            Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                header?.invoke()
                Box(Modifier.weight(1f).fillMaxWidth()) { content() }
            }
        }
    }
}
```

---

## 6. Migration Strategy

### Screen Inventory (23 total from `Screen` enum)

| Priority | Screen | Current File | Shell Type | Complexity |
|----------|--------|-------------|------------|------------|
| 1 | Home | HomeScreens.kt | MobileTabShell | Low |
| 2 | Tools | HomeScreens.kt | MobileTabShell | Low |
| 3 | Notes | Notes.kt | MobileTabShell | Low |
| 4 | Settings | Settings.kt | MobileTabShell | Medium |
| 5 | Phone | PhoneScreen.kt | MobileBlankShell | High (tabs, keypad, lists) |
| 6 | Messages | MessagesScreen.kt | MobileBlankShell | Medium |
| 7 | Music | MusicScreen.kt | MobileBlankShell | High (tabs, player, search) |
| 8 | Maps | MapsScreen.kt | MobileBlankShell | High (MapLibre, overlays) |
| 9 | Camera | CameraScreen.kt | MobileBlankShell | High (CameraX, custom UI) |
| 10 | Lock | LockScreen.kt | MobileBlankShell | Medium |
| 11 | QuickSettings | QuickPanel.kt | MobileBlankShell | Medium |
| 12 | Calculator | Calculator.kt | MobileBlankShell | Low |
| 13 | Clock | ClockScreen.kt | MobileBlankShell | Medium (3 tabs, wheels) |
| 14 | Markets | MarketsScreen.kt | MobileBlankShell | Medium |
| 15 | Contacts | ContactsBrowser.kt | MobileBlankShell | Low |
| 16 | Wifi | WifiScreen.kt | MobileBlankShell | Low |
| 17 | Bluetooth | BluetoothScreen.kt | MobileBlankShell | Low |
| 18 | Mobile | MobileScreen.kt | MobileBlankShell | Low |
| 19 | Display | Settings.kt | MobileBlankShell | Low |
| 20 | Camera (secure) | CameraScreen.kt | MobileBlankShell | High |
| 21 | Clock (alarm editor) | ClockScreen.kt | MobileStackShell | Medium |
| 22 | Markets editor | MarketsScreen.kt | MobileStackShell | Medium |
| 23 | Notes (editing) | Notes.kt | MobileStackShell | Low |

### Migration Order (Tracer-First Approach)

**Tracer Slice (do first, end-to-end):**
1. **Home Screen** → MobileTabShell + StatusBar + ToolCard + BottomNav
2. **Settings Screen** → MobileTabShell + SettingRow components

**Wave 1 (Core shells + high-impact):**
3. Notes → MobileTabShell
4. Tools → MobileTabShell
5. Phone → MobileBlankShell + KeypadKey + ToolCard (tabs)
6. Calculator → MobileBlankShell

**Wave 2 (Complex screens):**
7. Music → MobileBlankShell + Scrubber + Toggle + Chip
8. Maps → MobileBlankShell + Chip + Sheet overlays
9. Camera → MobileBlankShell + custom controls
10. Lock → MobileBlankShell (true black) + ProgressRing + KeypadKey
11. QuickSettings → MobileBlankShell + Toggle + Slider

**Wave 3 (Remaining):**
12. Messages, Contacts, Markets, Clock, Display, Wifi, Bluetooth, Mobile

### Risk Mitigation

| Risk | Mitigation |
|------|------------|
| Breaking existing screens during migration | Migrate one screen at a time, run Roborazzi after each |
| Font loading issues (Geist) | Test font loading on device early; fallback to Grotesk if needed |
| ColorScheme migration missing tokens | Audit all `Colors.*` usages before starting; grep for `Colors\.` |
| Shape inconsistencies | Define shape tokens in GoTheme; use `MaterialTheme.shapes.*` |
| Roborazzi baseline drift | Capture new baselines immediately after each screen migration |
| Performance regression | Profile on Nothing Phone (1); keep recomposition minimal |

---

## 7. Roborazzi Setup

### Current State
- Roborazzi 1.32.2 configured in build.gradle.kts
- ScreenshotTest.kt captures 5 screens via Compose rule
- Native graphics mode (@GraphicsMode.NATIVE)

### Required Enhancements

1. **Device configuration matrix** for Nothing Phone (1):
```kotlin
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
```

2. **Test per screen** with `@Preview` annotations for visual verification:
```kotlin
@Preview(device = "pixel_7_pro", showBackground = true, backgroundColor = 0xFF000000)
@Composable
fun HomeScreenPreview() { ... }
```

3. **Baseline capture script:**
```bash
./gradlew recordRoborazziDebug
```

4. **CI integration:** Add to GitHub Actions for PR validation.

---

## 8. Dependencies & Setup Steps

### New Dependencies Needed
1. **Geist font** — Download variable font (TTF/OTF), place in `res/font/geist.ttf`
2. **Material Symbols Variable font** — For iconography (FILL/WEIGHT/GRADE/OPSZ)
   - Can use `androidx.compose.material:material-icons-extended` with variable font support
   - Or bundle `MaterialSymbolsVariable.ttf` in `res/font/`

### Build.gradle.kts Updates
```kotlin
// Already present - Compose BOM 2024.12.01 includes Material3
// No new dependencies needed for core design system
```

### Font Loading (Style.kt)
```kotlin
@OptIn(ExperimentalTextApi::class)
private fun variable(res: Int, weight: Int) =
    Font(res, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight)))

val Grotesk = FontFamily(
    variable(R.font.space_grotesk, 400),
    variable(R.font.space_grotesk, 500),
    variable(R.font.space_grotesk, 700),
)

val Geist = FontFamily(
    variable(R.font.geist, 400),
    variable(R.font.geist, 500),
    variable(R.font.geist, 600),
)

val Mono = FontFamily(
    variable(R.font.jetbrains_mono, 400),
    variable(R.font.jetbrains_mono, 500),
    variable(R.font.jetbrains_mono, 600),
)
```

---

## 9. Testing Approach

### Unit Tests
- ColorScheme token resolution
- Typography scale mapping
- Shape token resolution
- Component rendering (snapshot via Roborazzi)

### Roborazzi Screenshot Tests
Per screen, capture:
1. Default state
2. Interactive states (pressed, focused, selected)
3. Dark mode (only mode supported)
4. Multiple sizes (if responsive)

### Device Testing
- Nothing Phone (1) running GoStupidOS
- Verify true black (`#000000`) on OLED
- Verify haptics on KeypadKey, Toggle
- Verify gesture areas don't conflict

---

## 10. Summary of Deliverables

| File | Purpose |
|------|---------|
| `GoTheme.kt` | Material3 ColorScheme, Typography, Shapes, GoTheme composable |
| `LightOSComponents.kt` | 7 reusable components with @Preview |
| `ScreenShells.kt` | 3 shell composables with @Preview |
| `Style.kt` | Updated with Geist font, deprecated Type/Colors/Space |
| `Common.kt` | Updated to use new tokens, deprecated old components |
| Screen files (15+) | Migrated to design system |
| `ScreenshotTest.kt` | Extended for all 23 screens |
| `baselines/` | Roborazzi golden images committed |

---

## Next Steps for Planner

1. Create detailed task breakdown with dependencies
2. Identify tracer slice (Home + Settings)
3. Define wave parallelization
4. Set up Roborazzi baseline capture in CI
5. Plan Geist font acquisition and integration
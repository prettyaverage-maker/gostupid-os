---
last_mapped_commit: 4869218ef6dec8638bc42a8cd767ad688908b53b
last_mapped_at: 2026-11-30
---
# Testing Patterns

**Analysis Date:** 2026-11-30

## Test Framework

**Runner:**
- JUnit 4.13.2
- Robolectric 4.14.1 (`@RunWith(RobolectricTestRunner::class)`)
- Config: `@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")`
- Graphics: `@GraphicsMode(GraphicsMode.Mode.NATIVE)` for Compose rendering

**Assertion Library:**
- JUnit `Assert` (`assertEquals`, `assertNull`, `assertTrue`)
- No Hamcrest, AssertJ, or Kotlin-specific matchers

**Run Commands:**
```bash
./gradlew test                          # Run all unit tests
./gradlew testOsDebugUnitTest           # The OS app's tests (also covers all shared code)
./gradlew testLauncherDebugUnitTest     # The launcher's own tests
./gradlew recordRoborazziOsDebug        # Record screenshot baselines (recordRoborazziLauncherDebug for the launcher)
./gradlew verifyRoborazziDebug          # Verify screenshots against baselines
```

## Test File Organization

**Location:**
- `app/src/testOs/java/com/gostupid/launcher/<feature>/<Name>Test.kt`
- Mirrors source package structure exactly

**Naming:**
- Logic tests: `*Test.kt` (e.g., `AppsLogicTest.kt`, `MapsLogicTest.kt`, `HereParsingTest.kt`)
- Screenshot tests: `*ScreenshotTest.kt` (e.g., `MapsScreenshotTest.kt`, `ScreenshotTest.kt`)

**Structure:**
```
app/src/testOs/java/com/gostupid/launcher/
├── apps/
│   ├── AppsLogicTest.kt
│   ├── AppsScreenshotTest.kt
│   ├── ClockTest.kt
│   └── MusicTest.kt
├── lock/
│   ├── SettingsLockLogicTest.kt
│   └── SettingsLockScreenshotTest.kt
├── maps/
│   ├── HereParsingTest.kt
│   ├── MapsLogicTest.kt
│   ├── MapsScreenshotTest.kt
│   └── TransitTest.kt
└── ScreenshotTest.kt
```

## Test Structure

**Suite Organization:**
```kotlin
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class MapsLogicTest {

    @Test
    fun parsesAutosuggestPlacesAndCategoryQueries() { ... }

    @Test
    fun parsesPlaceDetails() { ... }
}
```

**Patterns:**
- No `@Before`/`@After` — test data constructed inline per test
- `@Rule` for Compose test rules: `createAndroidComposeRule<MainActivity>()` or `createComposeRule()`
- Test names: descriptive, behavior-focused (`filtersContactsByNameOrDigits`, `polylineEncodeRoundTripsReadmeExample`)
- Single assertion per test typical; multiple related assertions grouped

## Mocking

**Framework:** None used

**Patterns:**
- No MockK, Mockito, or manual mocks
- Real implementations tested via Robolectric (Android framework, SharedPreferences, etc.)
- `HereClient` tests use real HTTP client with JSON strings — no network mocking
- `ContactsRepository.filter()` tested with real data lists
- `Router` tested as real object with mutable state
- Dependencies passed as constructor params or function args — no DI framework to mock

**What to Mock:**
- Not applicable — no mocking in this codebase

**What NOT to Mock:**
- Android framework (Robolectric provides shadows)
- Network responses (inline JSON strings in tests)
- Compose UI (tested via Compose test rules + Roborazzi)

## Fixtures and Factories

**Test Data:**
- Inline data literals in test functions
- `private val people = listOf(Contact(...), Contact(...))` (`AppsLogicTest.kt:27-30`)
- JSON strings for API responses (`MapsLogicTest.kt:22-28`, `HereParsingTest.kt:30-35`)
- Route/Place objects constructed inline with named params (`MapsLogicTest.kt:83-91`)

**Location:**
- Colocated with tests — no separate fixture/factory files
- Helper `private` functions in test class: `at(lat: Double)` (`MapsLogicTest.kt:97`)

## Coverage

**Requirements:** None enforced — no `jacoco` or coverage thresholds in Gradle

**View Coverage:**
```bash
./gradlew jacocoTestReport   # If jacoco plugin added (not currently)
```

## Test Types

**Unit Tests:**
- Pure logic: `ContactsRepository.filter()`, `formatCallTimer()`, `shortTime()`, `FlexiblePolyline.encode/decode`
- JSON parsing: `HereClient.parseSuggestions()`, `parseDetails()`, `parseRoutes()`
- State machines: `RouteTracker.locate()`, `NavigationSession.update()`, `VoiceGuide.prompt()`
- Algorithm correctness: `turnOf()`, `mainRoad()`, `simplify()`
- Router behavior: `Router.go()`, `Router.take()`

**Integration Tests:**
- Not a separate category — Robolectric tests exercise Android components (SharedPreferences, AlarmManager, NotificationManager) as "integration" via shadows

**Screenshot Tests (Roborazzi):**
- `ScreenshotTest.kt`: Full app flow (Home → Tools → Calculator → Settings → Notes)
- `MapsScreenshotTest.kt`: Map overlays with rendered backgrounds
- `AppsScreenshotTest.kt`, `SettingsLockScreenshotTest.kt`: Feature-specific UI states
- Compose rules: `createAndroidComposeRule<MainActivity>()` for full Activity, `createComposeRule()` for isolated Composables
- Background images loaded from `app/src/testOs/resources/maps/bg-*.png`
- Screenshots saved to `app/src/testOs/screenshots/` (git-tracked baselines)
- `@Config(qualifiers = "w412dp-h915dp-xxhdpi")` for consistent device config

**E2E Tests:**
- Not used — no Espresso, UI Automator, or device farm config

## Common Patterns

**Async Testing:**
```kotlin
// Coroutines tested via runBlocking implicitly (Robolectric runs on main thread)
suspend fun autosuggest(...) = withContext(Dispatchers.IO) { ... }
// Test calls suspend fun directly — Robolectric 4.14+ supports suspend in @Test
@Test
fun parsesAutosuggest() = runBlocking { ... }  // Not needed — @Test suspend works
```

**Error Testing:**
```kotlin
// JSON parsing error paths
json.optJSONArray("items") ?: return emptyList()
// Exception testing via runCatching in production; tests verify correct parsing
assertEquals(expected, HereClient.parsePlaces(json))
```

**Screenshot Test Pattern:**
```kotlin
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class MapsScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private fun render(name: String, background: String?, content: @Composable () -> Unit) {
        compose.setContent {
            Box(Modifier.fillMaxSize().background(Ink.surface)) {
                background?.let { bg ->
                    val bitmap = javaClass.classLoader!!.getResourceAsStream("maps/bg-$bg.png").use(BitmapFactory::decodeStream)
                    Image(bitmap.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                }
                content()
            }
        }
        compose.onRoot().captureRoboImage("screenshots/$name.png")
    }

    @Test
    fun explore() = render("10-maps-explore", "explore") {
        ExploreOverlay(status, exploreChips, bearing = 0f, following = true, {}, {}, {}, {}, {})
    }
}
```

**Router Test Pattern:**
```kotlin
@Test
fun routerHandsOverMatchingRoutesOnce() {
    Router.go(Route.Dial("0412"))
    assertNull(Router.take<Route.Conversation>())
    assertEquals(Route.Dial("0412"), Router.take<Route.Dial>())
    assertNull(Router.pending)
}
```

---

*Testing analysis: 2026-11-30*

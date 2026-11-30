---
last_mapped_commit: 4869218ef6dec8638bc42a8cd767ad688908b53b
last_mapped_at: 2026-11-30
---
<!-- refreshed: 2026-11-30 -->
# Coding Conventions

**Analysis Date:** 2026-11-30

## Naming Patterns

**Files:**
- PascalCase for classes and objects: `MainActivity.kt`, `LockScreen.kt`, `HereClient.kt`
- PascalCase for sealed interfaces/enums: `Route.kt`, `Tool.kt`, `Turn.kt`
- camelCase for functions and properties: `compute()`, `formatDistance()`, `press()`
- UPPER_SNAKE_CASE for constants: `ERROR`, `CALL_CHANNEL`, `INCOMING_ID`
- Test files: `*Test.kt` suffix (unit tests), `*ScreenshotTest.kt` (screenshot tests)

**Functions:**
- Verb-led names: `parseRoutes()`, `compute()`, `press()`, `formatCallTimer()`
- Extension functions for domain types: `Call.number()`, `LatLng.toString()`
- Private helpers prefixed with domain: `compute()`, `format()`, `turnOf()`, `roadName()`

**Variables:**
- camelCase: `display`, `stored`, `op`, `fresh`, `version`
- Boolean names: `isMuted`, `speaker`, `auto`, `enabled`, `following`
- Mutable state: `var` with `mutableStateOf` / `mutableIntStateOf` / `mutableFloatStateOf`
- Single-letter names only in tight loops: `it`, `i`, `p`, `q`

**Types:**
- Data classes for DTOs: `Place`, `Route`, `Maneuver`, `LockMarkets`, `RecentCall`
- Sealed interfaces for sum types: `Route`, `Suggestion`, `Tool`
- Enums for fixed sets: `Screen`, `Turn`, `Mode`, `CallKind`
- Objects for singletons/constants: `AllTools`, `HereKey`, `Router`, `Colors`, `Type`, `Space`, `Notice`

## Code Style

**Formatting:**
- Kotlin official style (enforced via `kotlin.code.style=official` in `gradle.properties`)
- 4-space indentation
- Max line length ~120 chars (soft)
- Trailing commas in multi-line argument lists
- No ktlint/detekt/spotless configured — relies on IDE/Kotlin formatter

**Linting:**
- No additional linting tools detected in Gradle configs
- Android Lint runs as part of standard build
- Compose compiler reports issues

## Import Organization

**Order (observed):**
1. Android/stdlib imports (`android.*`, `java.*`, `kotlin.*`, `kotlinx.*`)
2. AndroidX/Jetpack (`androidx.*`)
3. Third-party (`org.json`, `kotlinx.coroutines`, `com.google.gson`)
4. Project packages (`com.gostupid.launcher.*`)
5. Relative imports within same package (none observed — fully qualified)

**Path Aliases:**
- None configured — all imports fully qualified from `com.gostupid.launcher`

## Error Handling

**Patterns:**
- `runCatching { ... }.onFailure { ... }` for side effects that shouldn't crash UI (`Calls.kt:141-142`, `LockScreen.kt:93`)
- `try/catch` with specific exceptions: `UnknownHostException` → `HereException` (`Here.kt:147-148`)
- Custom sealed exception: `HereException(message: String) : Exception(message)` (`Here.kt:79`)
- Null-safe chains: `optJSONObject()?.let { ... }` throughout JSON parsing
- Permissions checked before sensitive operations: `checkSelfPermission` → early return + `Notice.show()` (`Calls.kt:137-139`)
- Graceful degradation: missing permissions → empty list / null / `Notice` instead of crash

**Result Types:**
- No `Result<T>` or `Either` — exceptions for network, null/empty for parsing, `Notice` for user-facing errors

## Logging

**Framework:** None explicitly — uses Android `Log` implicitly via `Notice` object for user-visible messages

**Patterns:**
- `Notice.show("message")` for transient user feedback (3s auto-dismiss)
- `Notice` backed by `mutableStateOf<String?>` + `LaunchedEffect` timer (`Common.kt:88-111`)
- No structured logging, no log levels, no file logging
- Debug builds only — release minify disabled

## Comments

**When to Comment:**
- Architecture rationale: "GoStupid draws its own lock screen on top of Android's" (`MainActivity.kt:66`)
- Non-obvious API behavior: "Android 14+ reports mute and audio route separately" (`Calls.kt:94`)
- Workarounds: "Backup for incoming calls: if the call screen can't open by itself..." (`Calls.kt:112`)
- Algorithm notes: "HERE's flexible polyline format (github.com/heremaps/flexible-polyline)" (`Here.kt:301`)

**JSDoc/TSDoc:**
- Not used — Kotlin uses KDoc (`/** ... */`) sparingly
- Public APIs undocumented — code is self-describing via naming
- No `@param`/`@return` tags observed

## Function Design

**Size:**
- Composable functions: 20-80 lines typical (single screen/component)
- Logic functions: 5-30 lines (`compute()`, `formatDistance()`, `turnOf()`)
- Large functions broken into private helpers: `HereClient.parseOne()` calls `mainRoad()`, `turnOf()`, `roadName()`

**Parameters:**
- Composable: `(modifier: Modifier = Modifier)` convention for layout flexibility
- Data classes for complex params: `NavUi` data class with 16 fields (`NavHud.kt`)
- Lambda callbacks: trailing lambda syntax (`onClick = {}`)

**Return Values:**
- Unit for side effects / Composables
- Data classes for parsed results
- Nullable for optional: `Place?`, `Route?`
- `List<T>` never null — empty list instead

## Module Design

**Exports:**
- Top-level `package com.gostupid.launcher` — most types visible
- `internal` for implementation details: `HereClient.get()`, `FlexiblePolyline` functions
- `private` for file-local helpers: `compute()`, `format()`, `simplify()`

**Barrel Files:**
- No barrel files — direct imports from source files
- Objects act as namespaces: `AllTools`, `Colors`, `Type`, `Space`, `Router`, `HereKey`

**Package Structure:**
```
com.gostupid.launcher
├── ui/                 # Shared Compose primitives (Common.kt, Router.kt)
├── maps/               # Maps feature (Here.kt, MapsScreen.kt, NavHud.kt, ...)
├── lock/               # Lock screen (LockScreen.kt, LockData.kt, LockState.kt)
├── clock/              # Clock/alarms/timers
├── phone/              # Phone/calls (Calls.kt, PhoneScreen.kt, InCallActivity.kt)
├── contacts/           # Contacts
├── messages/           # SMS
├── music/              # Music/Spotify
├── finance/            # Markets/portfolio
├── camera/             # Camera
├── settings/           # Settings screens
├── system/             # System integrations (Radios, Bluetooth, Wifi, Brightness, Sound, Torch)
└── *.kt                # App-level: MainActivity, Style, Tools, Settings, Calculator, Notes, Status, Lockdown, GoStupidApp
```

---

*Convention analysis: 2026-11-30*

---
phase: 10
name: One OS
branch: prototype/together
status: in_progress
started: 2026-12-06
depends_on: [9]
---

# Phase 10: One OS

## Objective
Together stops being a prototype beside the old launcher and becomes the only GoStupid. Every screen
shares one look (Outfit, black, no dividers, one top line), every move between screens is animated so
you can see where things go, and the two tools still missing from the home screen (maps in its card,
music) are built.

## Context
- Phase 9 shipped Together + Halo behind a Settings switch, with the classic tab launcher still present.
- User direction (2026-12-06): remove the previous OS options; map opens in the card like the camera;
  the swipe-down menu sweeps the tools away and reveals settings; build the music tool; screen changes
  must flow, never cut; settings in the new design. Direct fingerprint unlock is parked (needs an OS
  rebuild, see `os/README.md`); its code and Settings rows stay.
- Look locked in phase 9: Outfit, 34sp lowercase names packed at the bottom, typewriter labels, one red
  dot for "something is waiting", no dividing lines, an open tool has the whole screen, home by gesture.

## Decisions
| Decision | Why |
|---|---|
| Delete the classic home, tools grid, notes tab, bottom tab bar, classic lock screen and lock-widget settings | "This is the new version"; two layouts doubled every change |
| A small back stack replaces the tab model | Settings → Wi-Fi → back must return to Settings; home is the base |
| One `TopLine` for every screen, where the say-it line sits | Tool name appears once, in the same place, everywhere |
| Secondary tools (clock, calculator, contacts, markets) live in the pull-down and in say-it | No tools grid any more; they still need to be findable |
| Music and Maps cards reuse the existing engines (`SpotifyPlayer`, `GoMap`) | They already work; only the surface is new |
| Lock-screen weather/markets widgets are removed with the classic lock | Not part of the two-rings lock; Markets itself stays as a tool |

## Tasks

### 10-01 Remove the classic launcher
- **Files:** `MainActivity.kt`, `Tools.kt`, `HomeScreens.kt` (delete), `Notes.kt` (delete), `lock/LockScreen.kt` (delete),
  `settings/LockWidgets.kt` (delete), `lock/LockData.kt`, `Settings.kt`, `ScreenShells.kt`, `together/TogetherModel.kt`, tests.
- **Action:** Together is always on. `Screen` loses Tools, Notes, LockWidgets and the tab flags. A back stack
  replaces `tab`. Only the two-rings lock remains. Remove the Layout switch.
- **Verify:** builds; no reference to the deleted pieces; suite green.

### 10-02 One top line and flowing screen changes
- **Files:** `ScreenShells.kt`, `MainActivity.kt`, `together/TogetherHome.kt`, `together/Flow.kt` (new).
- **Action:** `TopLine(title, onBack)` at the say-it position for every non-home screen. Screen changes slide
  and fade in the direction of travel (forward in from the right, back out to the right). Opening a tool
  flies its name from its row up into the top line; closing flies it back. Lists inside tools (notes,
  messages, phone keypad) slide the same way.
- **Verify:** screenshot mid-transition shows both screens; back/home gestures still work.

### 10-03 Pull-down: tools sweep away, controls appear
- **Files:** `QuickPanel.kt`, `MainActivity.kt`.
- **Action:** Dragging down on the home screen moves the card and names down and out as the controls fade in
  on plain black: wifi, bluetooth, mobile data, airplane, torch, sound, auto brightness as word rows with
  their state, a brightness bar, now-playing, the secondary tools, and "all settings". Hold a row for its page.
- **Verify:** screenshot of the controls; drag test opens and closes it.

### 10-04 Settings in the new look
- **Files:** `Settings.kt`, `settings/SettingsUi.kt`, `settings/*.kt` as needed.
- **Action:** Settings is a normal screen under `TopLine`. Rows are name + state, small typewriter section
  labels, no chevrons, no dividers, no switches (state is a word). Same functions as before.
- **Verify:** screenshots of settings, wifi, display.

### 10-05 Maps in its card
- **Files:** `together/CardMap.kt` (new), `together/TogetherHome.kt`, `maps/MapsScreen.kt`.
- **Action:** The maps tool opens like the camera: a rounded live map centred on you, "where to?" and your
  saved places under it, and FULL → for the whole map. A place tapped in the card opens the full map on it.
- **Verify:** card renders (placeholder without key/permission in tests); tapping opens `Screen.Maps`.

### 10-06 Music tool
- **Files:** `together/CardMusic.kt` (new), `together/TogetherModel.kt`, `together/TogetherHome.kt`.
- **Action:** `music` joins the home names. Its card shows what's playing with previous / play / next and a
  progress bar, then liked songs, recently played and your playlists to start with one tap. Not set up or
  signed out → one line that opens the full Music screen to finish. FULL → opens the library and search.
- **Verify:** card renders in each state; say-it "music" opens it; logic tests for the state mapping.

### 10-07 Verify and ship
- Record screenshots, full suite, bump to 0.30.0, build + verify signer, SUMMARY.md, STATE.md, ROADMAP.md.

## Success criteria
- No Classic/Together switch; the app has one home, one lock, one settings.
- Every screen change is animated; no screen appears with a cut.
- Pull-down on home reveals controls with the tools visibly leaving.
- Maps opens in a card with a live map; music is a home tool that plays.
- Suite green; APK signed with the usual key.

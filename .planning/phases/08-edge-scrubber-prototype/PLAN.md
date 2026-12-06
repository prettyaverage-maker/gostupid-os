# Phase 8 — Edge Scrubber Prototype

**Goal:** Prove the edge-scrubber home (from the five Stitch mockups: Phone, Messages, Camera,
Notes, Maps) on the phone, alongside the current layout, before replacing it.

**Branch:** `prototype/edge-scrubber` (merged to `main` only after sign-off).
**Switch:** Settings → Layout → Edge scrubber (prototype). Classic stays the default.

## Design (from the mockups)
- Pure black stage, no cards or pills. Big time top-left (Space Grotesk 32), hand toggle `R`/`L`
  top-right (mono 11, muted). Battery bottom-left (mono 10, muted).
- A vertical rail on the thumb edge (14dp track, 64dp white thumb with glow, faint "trail" at the
  previous position). Five detents, top to bottom: Phone, Messages, Camera, Notes, Maps.
- Touch or drag the rail to scrub. Each detent change: haptic tick, the stage switches with a
  260ms sweep (fade, rise, de-blur), and a cue flashes next to the thumb: icon + live clue
  (last caller, "1 new", "1x", "4 lines", saved places). The cue fades 900ms after release.
- `R`/`L` flips the rail to the other edge and right-aligns the stage.
- Stages are bare typography:
  - **Phone:** "+ New call", recents. New call opens an inline text keypad with Back / Call →.
  - **Messages:** "+ New message", threads with an unread dot. Tap opens an inline reply; Send →.
  - **Camera:** live viewfinder full-bleed with the camera's own controls.
  - **Notes:** faint ghost of the previous tool's title, note title (first line), lines,
    "NEW LINE +". Tap to edit in place.
  - **Maps:** "Where to?", Home / Work / recent places. Tap opens the full map.

## Tasks
1. Edge gestures only claim a swipe in their own direction (so the vertical rail isn't stolen).
2. `edge/` package: tool model with live clues, rail, cue, sweep, shell with hand toggle.
3. Stages with real data: call log + contacts, SMS threads + send, notes prefs, camera, places.
4. Settings → Layout toggle; MainActivity shows the edge home when it's on.
5. Screenshot tests for each stage and the left-hand layout; unit tests for detent maths.
6. Ship an APK from the branch for on-phone review.

## Success criteria
- Scrubbing the rail switches tools with a tick and a sweep, both edges.
- Calls, texts, notes work from the stages without leaving the edge home (Maps/Camera may open
  their full screens).
- Classic layout unchanged; turning the prototype off restores it.

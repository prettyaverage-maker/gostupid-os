---
phase: 10.1
name: In place, one motion
branch: prototype/together
status: in_progress
started: 2026-12-06
depends_on: [10]
---

# Phase 10.1: In place, one motion

## Objective
A tool opened from home is the whole tool, in place. Nothing loads a second screen. Opening and
closing is one continuous movement where every part moves together, and it has to feel smooth on
the phone. Swiping up on home reveals the other tools.

## Context (user, 2026-12-06, after 0.30.0)
- "Make each tool selected the full version. I don't want it to reload new screens. Everything moves together."
- "A swipe up on the main screen reveals all other tools (not listing them in settings)."
- "Animations are not smooth at all. These need to feel extremely smooth and flow naturally."

## Diagnosis of the roughness
1. Every APK so far was a **debug** build, which Android runs unoptimised. Ship the release build type
   (same key, not debuggable).
2. Opening a tool ran six separate animations with different lengths (card 240ms, gap 260, heights 260,
   name flight 280, content 280+70 delay, dimming 140). They can't land together.
3. The tool's content was re-laid-out at a new height every frame while its section grew.
4. The pull-down launched a coroutine per finger movement, so it trailed the finger by a frame.

## Tasks
### 10.1-01 One motion
- `together/TogetherHome.kt`: a single spring-driven progress value drives the card, the gap, every row,
  the travelling name and the content. Content is laid out once at its final size and revealed by clipping.
  The travelling name scales in a layer (no text re-layout).
- `QuickPanel.kt`: the drag sets its value directly; a spring settles it.
- `together/Flow.kt`: the same spring feel for screen changes.

### 10.1-02 Full tools in place
- Phone, Messages, Music, Maps and Camera open as their complete versions inside the home screen:
  no FULL →, no second screen. Their own back steps (a conversation back to the inbox) use the same
  back gesture before home. The top line shows where you are inside the tool.
- Requests from elsewhere (a notification, "call maya") open the tool on home too.
- Remove the cut-down stages and cards they replace.

### 10.1-03 Swipe up for the other tools
- Dragging up on home (or the home gesture when already home) raises the rest: settings, clock,
  calculator, contacts, markets and other installed apps. Remove that list from the controls.

### 10.1-04 Verify and ship
- Suite green; release APK, signer verified; SUMMARY, STATE.

## Success criteria
- No tool opened from home navigates to another screen.
- One animation value per transition; nothing lands at a different time.
- Swipe up on home shows the other tools; swipe down shows controls.
- The shipped APK is not debuggable.

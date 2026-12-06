---
phase: 10.1
name: In place, one motion
status: complete
completed: 2026-12-06
version: 0.31.0 (release build)
tests: 113 passing
---

# Phase 10.1 Summary

## What was built
| Task | Result |
|---|---|
| 10.1-01 One motion | One critically damped spring value (`openness`) places the card, the gap, every name, the travelling name and the tool. The tool is laid out once at full size and uncovered by clipping; the travelling name is scaled in a layer. The pull-down sets its value directly from the finger and a spring settles it. Screen changes use the same spring. |
| 10.1-02 Full tools in place | Phone, Messages, Music, Maps and Camera open as their complete screens inside the home screen. `open(Screen.Phone)` and friends (notifications, call links, say-it) route to the home tool via `TogetherLayout.wanted`. Back steps inside the tool first, then home. The top line shows the tool's own title. The cut-down stages and the camera/map/music cards are removed. |
| 10.1-03 Swipe up for the other tools | Pushing up on home (or the home gesture when already at rest on home) raises contacts, clock, calculator, markets, settings and other installed apps. Removed from the controls. |
| 10.1-04 Verify and ship | 113 tests pass. Shipped APK is the release build type: same key, not debuggable. |

## Decisions
- Ship release builds from now on. Debug builds run unoptimised and were the most likely cause of rough animation on the phone.
- Embedding the existing full screens beats maintaining a cut-down card and a full screen per tool; the cards from phase 10 are gone as a result, including the camera card the user liked. The camera and map keep rounded corners in place.

## Not verified on a phone
- Whether motion is now smooth (the reason for this phase), the camera and map running inside the home screen, the swipe-up drawer under a real finger.

## Known gaps
- The embedded Phone, Messages and Music screens still use older components (pills, filled buttons, tab chips). Restyling them is phase 11.
- Test count fell from 120 to 113: tests for the removed cards and stages went with them.

---
phase: 10
name: One OS
status: complete
completed: 2026-12-06
version: 0.30.0
tests: 120 passing
---

# Phase 10 Summary: One OS

## What was built
| Task | Result |
|---|---|
| 10-01 Remove the classic launcher | Done. Classic home, tools grid, notes tab, bottom tab bar, classic lock screen, lock-widget settings and the Layout switch are deleted. `Screen` is a plain list; a back stack replaces the tab model. |
| 10-02 One top line, flowing screen changes | Done. `TopLine` sits where the say-it line sits on every screen. Screens slide the way you're going (`together/Flow.kt`). Opening a tool flies its name from its row into the top line and back; tool content fades in and out; notes and messages lists slide to their detail. |
| 10-03 Pull-down controls | Done. Dragging down on home moves the card and names down and out while the controls fade in: seven controls as word rows, brightness bar, now playing, clock/calculator/contacts/markets, all settings. Hold a row for its page. Back, home and the arrow close it. |
| 10-04 Settings in the new look | Done at the top level: rows are name + state word, typewriter section labels, no chevrons, dividers or switches. Shared row components restyled, so Wi-Fi/Bluetooth/Mobile rows follow. |
| 10-05 Maps in its card | Done. `CardMap`: rounded live map centred on you, WHERE TO?, saved places, FULL →. `MapsLaunch` hands a chosen place or search to the full map. |
| 10-06 Music tool | Done. `music` is the sixth home name. `CardMusic`: now playing, progress, previous/play/next, liked songs, recently played and playlists to start in one tap; a set-up line when Spotify isn't ready. |
| 10-07 Verify and ship | 120 tests pass. 0.30.0 built and signed with the usual key. |

## Deviations from the plan
- Tasks 10-01 to 10-06 were committed together: the frame rewrite (`MainActivity`), the home screen and the new cards depend on each other and would not compile separately.
- Lock-screen weather, markets and now-playing widgets went with the classic lock (decision recorded in PLAN.md). The weather source was removed; Markets remains a tool.

## Not verified on a phone
- The live map inside the card (tests show the no-key notice), Spotify playback from the card, the feel and speed of every transition, pull-down drag on the real touch screen.

## Known gaps, for the next phase
- Pages below the top level (Wi-Fi list switch, Clock tabs and buttons, Calculator, Markets, Contacts, full Music, full Maps panels, in-call screen) still use older components: pills, switches, filled buttons.
- Phone and Messages tools are the phase 9 versions; the user has not yet chosen among the A/B/C variations in `phases/09-together-halo/tools.html`.
- Direct fingerprint unlock is parked: needs an OS rebuild so the built-in app carries its permissions (`os/README.md`).
- One full-suite run stalled in `MusicTest.podcastScreen` and did not reproduce in four further runs; watch for it.

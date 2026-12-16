---
gsd_state_version: "1.0"
milestone: LightOS v1
milestone_name: Roadmap
status: phase_10_complete
stopped_at: context exhaustion at 77% (2026-12-01)
last_updated: "2026-12-16T13:30:00.000Z"
state_head: f447bbb81ed8df500efab60bf5a205245de98056
progress:
  total_phases: 7
  completed_phases: 0
  total_plans: 1
  completed_plans: 0
  percent: 0
project: lightos
phase_status: not_started
git_commit: 4869218ef6dec8638bc42a8cd767ad688908b53b
current_phase: 10
---

# LightOS — Project State

## Current Status
**0.44.0** on `prototype/together` (203 OS tests + 23 launcher tests). Phase 16 (paper and dots) opened 2026-12-14: a new look (a map drawn in dots, cards with typewriter labels and dot marks, one soft red light) and nine Bencho interactions, laid out as ten screens on a design canvas to go through one at a time; nothing in the app has changed for it yet (see `phases/16-paper-and-dots/16-PLAN.md`). Phase 15 (a launcher that works like a launcher): slices 15-01 to 15-03 are built and none has been confirmed on a phone yet. The launcher no longer opens over a locked phone (a bug from 0.36.0, fixed in 0.40.1). Messages swipe to archive or delete and show ten conversations at a time. Pushing up on home lists every app with find, sort, hide, info and uninstall; any app can sit on the home screen and any tool can be taken off it. With notification access, a filter holds back what can wait and other chat apps' conversations sit in Messages with replies. From 0.43.0 the launcher is built with the user's Google key: Google's map, places and routes, with the drive handed to Google Maps (search and routing checked against Google's real answers; the map itself not yet seen on a phone). Next: 15-04 small things (weather, unlock count, folders, reordering home), then whatever the phone shows.

## Phase Progress
| Phase | Name | Status | Started | Completed | Notes |
|-------|------|--------|---------|-----------|-------|
| 0 | Onboarding | ✅ Done | 2026-11-30 | 2026-11-30 | Codebase map, planning docs created |
| 1 | Design System Foundation | ⏳ Pending | — | — | Blocks all subsequent phases |
| 8 | Edge Scrubber Prototype | ⏭ Superseded by phase 9 | 2026-12-06 | — | Branch prototype/edge-scrubber |
| 9 | Together + Halo Home | ✅ Done (0.24.1-together) | 2026-12-06 | 2026-12-06 | Home, halo, two-rings lock, notes as blocks, look locked in. Direct fingerprint parked (needs OS rebuild) |
| 10 | One OS | ✅ Done (0.30.0) | 2026-12-06 | 2026-12-06 | Classic removed, flow transitions, controls pull-down, settings, maps card, music tool. See phases/10-one-os/SUMMARY.md |
| 10.1 | In place, one motion | ✅ Done (0.31.0) | 2026-12-06 | 2026-12-06 | Full tools open in place, one spring per transition, swipe-up drawer, release builds. See phases/10.1-in-place/SUMMARY.md |
| 10.2 | Hands and first impressions | ✅ Done (0.32.0) | 2026-12-06 | 2026-12-06 | Swipes that undo themselves, GoStupid keyboard, sent text lands in thread, own icon and black start-up, new boot animation in the OS kit. See phases/10.2-hands/SUMMARY.md |
| 11 | Say it, understood | ✅ Done (0.34.0) | 2026-12-06 | 2026-12-06 | Instant rules, then Qwen3 1.7B through llama.cpp for what they miss; grammar-locked to eleven actions, checked in code, nothing runs without Go. Phone measurements pending. See phases/11-say-it-understood/SUMMARY.md |
| 12 | Tools as picked | ✅ Done (0.34.0) | 2026-12-06 | 2026-12-06 | Phone C (keypad that spells names), Messages A (inbox, bubbles), Notes B, Camera A (in the card, roll in place), Maps B (map first, Where to? at the bottom). See phases/12-tools-as-picked/SUMMARY.md |
| 13 | Build notes from the phone | ✅ Done (0.35.0) | 2026-12-07 | 2026-12-07 | One-page notes, one-handed tools, smarter say-it rules, predictive keyboard, black Android settings, standalone launcher APK. See phases/13-build-notes/SUMMARY.md |
| 13.1 | Two products, one codebase | ✅ Done (0.36.0) | 2026-12-08 | 2026-12-08 | `os` and `launcher` flavors, split manifest, Product.kt per app, handoffs to the phone's own apps, launcher key. See phases/13.1-two-products/SUMMARY.md |
| 13.2 | The launcher's own screens | ✅ Done (0.39.0) | 2026-12-08 | 2026-12-08 | Own Phone, Messages and Calendar on the launcher; top line laid out around a centred camera hole. See phases/13.2-launcher-own-screens/SUMMARY.md |
| 14 | Stream home | ↩ Set aside | 2026-12-08 | 2026-12-08 | Type-first home built as 0.37.0, reverted in 0.38.0: the user preferred the word-list home. Sketches kept. See phases/14-stream-home/PLAN.md |
| 15 | Talk to it | ⏳ Planned | — | — | On-device speech-to-text (whisper.cpp) into the say-it line, spoken replies |
| 16 | Every page in the new look | ⏳ Planned | — | — | Map sheets and navigation, in-call, Contacts, Clock, Calculator, Markets, Wi-Fi list |
| 2 | Widget System Core | ⏳ Pending | — | — | Depends on Phase 1 |
| 3 | Widget Implementations | ⏳ Pending | — | — | Depends on Phase 2 |
| 4 | Gesture Navigation | ⏳ Pending | — | — | Depends on Phase 1 |
| 5 | Lock Screen Redesign | ⏳ Pending | — | — | Depends on Phase 1 |
| 6 | Quick Settings Overhaul | ⏳ Pending | — | — | Depends on Phase 1 |

## Key Decisions Logged
| Date | Decision | Rationale |
|------|----------|-----------|
| 2026-11-30 | Use Glance (Jetpack Compose for widgets) over RemoteViews | Modern, type-safe, shares design system composables |
| 2026-11-30 | Keep single-Activity + NavState enum architecture | Working well, no need to migrate to Navigation Compose |
| 2026-11-30 | Health Connect for step counter (not Google Fit) | API 31+ native, better privacy model |
| 2026-11-30 | Twelve Data API for finance widget | Already integrated in Markets screen |
| 2026-11-30 | Spotify App Remote for music widget | Already integrated, local AAR |
| 2026-11-30 | Custom gesture overlay (not system gesture APIs) | Full control, works on all API 31+ devices |
| 2026-11-30 | True black (`#000000`) lock screen for OLED | Nothing Phone (1) has OLED display |

## Open Questions
| Question | Status | Resolution Target |
|----------|--------|-------------------|
| AOD support on Nothing Phone (1) hardware? | 🔍 Researching | Phase 5 start |
| Gesture conflict with MapLibre pan/zoom? | 🔍 Researching | Phase 4 start |
| WorkManager minimum interval reliability on GoStupidOS? | 🔍 Researching | Phase 2 start |
| BiometricPrompt customization limits? | 🔍 Researching | Phase 5 start |

## Active Blockers
| Blocker | Impact | Mitigation |
|---------|--------|------------|
| Requires GoStupidOS build for privileged permissions | Cannot test airplane mode, quick settings tiles fully on stock Android | Develop on target device; mock system APIs for unit tests |
| No CI/CD pipeline | Manual verification only | Document manual test procedures per phase |

## Next Actions
1. **Run `/gsd-discuss-phase 1`** — Clarify Phase 1 approach before planning
2. **Run `/gsd-plan-phase 1`** — Create detailed PLAN.md with task breakdown
3. **Run `/gsd-execute-phase 1`** — Execute design system implementation

## Context for Resume
- **Codebase:** Gostupid Launcher (Kotlin, Compose, single Activity)
- **Target:** Nothing Phone (1) + GoStupidOS (device owner)
- **Design Reference:** LightOS HTML mockups (provided in onboarding)
- **Key Files:** `MainActivity.kt` (NavState), `GoStupidApp.kt`, `app/build.gradle.kts`
- **Privileged Permissions:** `WRITE_SECURE_SETTINGS`, `NETWORK_AIRPLANE_MODE`, `MODIFY_PHONE_STATE` — only on GoStupidOS

## Session

**Last session:** 2026-12-01T11:03:25.602Z
**Stopped at:** context exhaustion at 77% (2026-12-01)
**Resume file:** None

## 0.50.0 (2026-12-16)
Phase 16, paper and dots, is built in five slices: the shared look with Home and Controls; Call and
Incoming call; Note and Messages; Music, Markets and Wi-Fi; Maps in dots with the fold. 459 OS and 33
launcher tests pass. Both release APKs build. Nothing in this phase has been tried on a phone.

---
phase: 11
name: Say it, understood
branch: prototype/together
status: done
started: 2026-12-06
depends_on: [10.2]
---

# Phase 11: Say it, understood

## Objective
The say-it line does what a sentence asks, not only what a tool is called: "wake me at 6:40",
"timer 10 min", "text maya running late", "add oat milk to groceries", "directions to the airport",
"torch on", "15% of 80". Instantly for the common things; a small on-device model for the rest.

## Decisions (user, 2026-12-06)
- Model: **Qwen3 1.7B**, run through **llama.cpp**, chosen over Gemma 3 / 3n. Reasons: trained for
  structured tool calls, thinking mode can be switched off, Apache 2.0, and llama.cpp is its natural
  runtime (Gemma 3n's memory design depends on Google's runtime).
- Nothing leaves the phone. The model may only choose from the fixed list of actions the rules already
  use, and is loaded while typing and released after, never resident in the background.

## Tasks
### 11-01 Instant rules
- `together/Understand.kt`: a pure parser from a sentence to an `Act` (alarm, timer, note, add-to-note,
  directions, text with a message, switches, ringer, brightness, a sum). No model, no delay, fully tested.
- `together/TogetherModel.kt`, `TogetherHome.kt`: understood actions lead the suggestions; Go runs them and
  a short notice confirms. A text is opened with its message written, not sent, so nothing leaves by mistake.
- Supporting hooks: a draft on `Route.Conversation`, a destination for the map, `Sound.set`.

### 11-02 The model (done, see SUMMARY)
- Build llama.cpp for arm64 (needs the Android NDK in the build environment and the OS kit).
- `sayit/Model.kt`: load a GGUF from the phone's storage on first keystroke, constrain output to the `Act`
  grammar, time out to the rules' answer, release after idle.
- Settings row: model present / absent, with the adb command to push the file.
- Measure on the phone: load time, time to answer, memory. Keep only if the wait is acceptable.

## Success criteria
- Each sentence form above produces the right action in tests, and nothing is sent or changed without Go.
- With no model present the say-it line behaves exactly as with rules alone.

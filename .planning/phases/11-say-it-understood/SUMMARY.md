---
phase: 11
name: Say it, understood
status: in_progress (11-01 done, 11-02 next)
updated: 2026-12-06
version: 0.33.0 (release build)
tests: 131 passing
---

# Phase 11 Summary (so far)

## 11-01 Instant rules: done
- `together/Understand.kt`: a pure parser from a sentence to an `Act`. Alarms ("wake me at 6:40", "alarm 7",
  "alarm in 30 min"), timers ("timer 10 min", "10 minute timer", "1h 30m", "1:30"), switches (wi-fi,
  bluetooth, torch, airplane, mobile data), ringer, brightness, a text with its message, a quick note,
  "add X to <note>", directions, and sums. Ignores "please" and similar.
- `together/Doing.kt`: performs an `Act`. A text is opened with its words written, never sent.
  A line added to a to-do list is a to-do.
- Understood sentences lead the say-it suggestions with a hint ("in 8 h 26 min", "starts now", "to groceries").
- Hooks added: a draft on `Route.Conversation`, `MapsLaunch` for a destination, `Sound.set`.
- 8 new tests in `UnderstandTest`.

## Also settled this session
- Sent texts vanished because GoStupid wasn't the phone's messaging app. `adb shell cmd role add-role-holder
  android.app.role.SMS com.gostupid.launcher` granted it; the phone's log then showed sends stored
  (`content://sms/9`, `/11`) and marked sent. Why the role wasn't granted at first boot is still unknown
  (the OS overlay names GoStupid as the default); worth checking after the next OS build.

## 11-02 The model: next
- Feasible from this build environment: the llama.cpp source is reachable and the Android NDK (28.x) can be
  installed with the SDK manager.
- Not started: native build, JNI, GGUF loading, the action grammar, on-phone measurements.

## Not verified on a phone
- Every rule's effect on the real phone (alarms ringing, timer, switches, the map arriving on a search).

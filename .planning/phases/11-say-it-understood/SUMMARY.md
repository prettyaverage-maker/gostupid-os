---
phase: 11
name: Say it, understood
status: done, pending measurements on the phone
updated: 2026-12-06
version: 0.34.0 (release build)
tests: 149 passing
---

# Phase 11 Summary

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

## 11-02 The model: built
Qwen3 1.7B (4-bit, 1.1 GB) runs on the phone through llama.cpp and takes the sentences the rules miss.

- **Native** (`app/src/main/cpp/gosay.cpp`, `tools/sayit/build-native.sh`): llama.cpp at `4f96610` linked
  statically into `libgosay.so` (5.2 MB, arm64, 16 KB pages, no dependencies beyond the system's). Built
  outside Gradle and committed under `jniLibs`, so the app build needs no NDK. The bridge keeps the
  instructions in the model's memory and reads only the new sentence each time; the first read is saved to
  disk (91 MB) and restored in ~40 ms afterwards.
- **What the model may say** (`assets/sayit/grammar.gbnf`): the output is constrained by grammar to one of
  eleven flat objects: alarm, timer, note, directions, text, call, switch, ringer, brightness, open, none.
  It cannot produce anything else. Thinking is switched off.
- **What happens to what it says** (`sayit/SayPrompt.kt`): every answer is checked and turned into the same
  suggestion a rule would make. A contact must be a real contact, a list a real list, a time a real time.
  Times and durations are copied by the model as said ("quarter to seven", "an hour and a quarter") and
  worked out in code (`together/Spoken.kt`), because the model's arithmetic was wrong about one time in
  three. Nothing runs until Go is pressed on the suggestion; a text is still only opened as a draft.
- **Life** (`sayit/SayModel.kt`): wakes on the first keystroke, is asked 650 ms after you pause on a
  sentence of two or more words that no rule understood, is dropped mid-answer if you type on, and is let
  go 90 seconds after the last keystroke and whenever the phone locks.
- **The file** (`sayit/ModelFile.kt`): not in the APK. Settings → Say it → Get Qwen3 1.7B fetches it from
  Hugging Face (unsloth's 4-bit build) over unmetered Wi-Fi, resumes if interrupted, and refuses the file
  unless its SHA-256 matches the one tested here. Or push it from a computer:
  `adb push model.gguf /sdcard/Android/data/com.gostupid.launcher/files/sayit.gguf`, then tap Get.
- **Measured on the build machine** (4 x86 cores, not the phone): load 1 s, first read of the instructions
  9 s (once), each answer 0.8–2.4 s. 32 of 36 held-out sentences as expected (`tools/sayit/eval.py`); the
  four misses were three cautious "none"s and one inverted ringer.
- Tests: `SayPromptTest` (8), `SpokenTest` (3). `tools/sayit/check-host.sh` drives the real bridge through
  JNI on a desktop.

## Not verified on a phone
- Every rule's effect on the real phone (alarms ringing, timer, switches, the map arriving on a search).
- **The model on the Phone (1)**: that the library loads, how long the first read and each answer take, and
  memory while awake. Read them with `adb logcat -s GoSay`. If answers take much over ~4 s, the options are
  the 0.6B model or a shorter instruction list.

---
phase: 13
name: Build notes from the phone
status: done (notes 4, 5, 6, 8 carried to later phases)
updated: 2026-12-07
version: 0.35.0 (release build, plus a standalone launcher build)
tests: 167 passing
---

# Phase 13 Summary

Worked through the user's "Build notes" note from the phone running 0.34.0.

| # | Note | What happened |
|---|------|---------------|
| 1 | Predictive text on keyboard | Done: strip of three words, slip fixing, your own words |
| 2 | Doubles up note lines | Fixed by 13-01: a note is one text field now |
| 3 | Keyboard hard to use (size) | Done: taller round-ended keys that fill their space, no dead gaps, letter shown above the thumb |
| 4 | RCS and MMS? | RCS can't be done (see below). MMS → phase 14 |
| 5 | Telegram, WhatsApp, Messenger in one app | → phase 14, through their notifications, with limits |
| 6 | Stock lock screen on first boot | OS build only (see below) |
| 7 | AI search not smart enough | Done in the rules, so it works without the model |
| 8 | Talk to it | → phase 15 |
| 9 | Maps to current location on opening | Done |
| 10 | LineageOS settings in our look | Done from the app; needs a restart and a look on the phone |
| 11 | One-handed tools | Done for Notes and Messages |
| 12 | Icons for line kinds; typed text stays on screen | Done |
| 13 | Paragraphs separate; select all stays in one | Fixed by 13-01 |
| + | APK launcher for the other phone | Done: `gostupid-0.35.0-launcher.apk` |

## 13-01 Notes as one page
- `together/NoteText.kt`: a note's body is one text. Each line carries its kind as a two-character marker
  (`# `, `• `, `○ `, `● `). Pure functions for lines ↔ text, return on a list line, the `-`/`[]`/`#`
  shortcuts, one-backspace-makes-it-plain, joining lines, setting a kind, ticking, and keeping the cursor out
  of markers. `NoteTextTest` (6).
- `together/Notes.kt`: the editor is a title and one `BasicTextField`. Markers are styled in place with an
  identity offset mapping (a heading's shrunk to nothing, a to-do's invisible and 30dp wide with the ring
  drawn over it), so select-all, cursor movement and scrolling cover the whole note and the cursor's line is
  kept above the keyboard. Tapping a ring ticks it. Bottom row: ‹ NOTES, four kind icons, PIN, DELETE.
- Why lines doubled: every line was its own field, and splitting text between fields while the keyboard was
  still composing a word made the keyboard commit that word again into the new field.
- Not done: a hanging indent for wrapped list lines. Paragraph styles give it, but inside a text field each
  styled paragraph gains an empty line.

## 13-02 One hand, and the map where you are
- Notes list and Messages inbox stack up from the bottom (newest lowest) with + NEW NOTE / + NEW MESSAGE
  underneath. New message: field at the bottom, people stacking up. Conversation: ‹ MESSAGES and CALL under
  the reply field.
- Map: opens at street level on the last place any provider knew (or where the map last had you), then
  moves to the real fix. Before, it kept whatever zoom the map started at.

## 13-03 Say it, smarter without the model
- Texting: tell / ask / let…know / remind / reply to / send…a text / message…saying; full names; a name
  typed one letter out or cut short once a message follows. "ask maya if she is free" becomes "Are you free?".
- Calling: ring / phone / dial / give…a call.
- Directions: many more ways of asking; "coffee near me" and "nearest chemist" list what's around;
  a named place is looked up and its route opened, instead of stopping at a search list.
- A sentence nothing understood, with no model on the phone, now says so and links to Settings → Say it.
- Unknown: whether the model was on the phone when the note was written. The rules were the weak part
  either way. Still wanted: `adb logcat -d -s GoSay` after a few sentences with the model installed.

## 13-04 Keyboard
- Keys: 58dp rows, round-ended pills 5dp apart, 23sp letters, the pressed letter in a bubble above it,
  every touch resolved to the nearest key.
- `keyboard/Predict.kt`: `Lexicon` (99,312 English words with frequencies from AOSP LatinIME, Apache 2.0,
  built by `tools/keyboard/build-wordlist.py` into `assets/keyboard/en.txt`), completions, corrections one
  slip away (swapped letters, the key next door, a missed or doubled letter, a missing apostrophe; stricter
  for short words), `UserWords` (yours after two uses, kept in the app's storage), `suggest()`.
- Space or punctuation fixes a slip; backspace straight after restores what was typed and keeps it. Names in
  your contacts are never corrected. No strip in password, address or no-suggestion fields (the say-it line).
- Settings → Keyboard: Suggest words, Fix slips.
- Caught before shipping: Android's packaging unpacks and renames `.gz` assets, so the list is plain text.
- `PredictTest` (7), `KeyboardTest` additions.

## 13-05 Android's settings in black and white
- On GoStupidOS only: dark mode (`ui_night_mode`), LineageOS's pure-black theme (`berry_black_theme` through
  the LineageOS settings provider; `lineageos.permission.WRITE_SETTINGS` is a normal permission), and the
  monochrome palette that was already applied.
- Settings → Android → All of Android's settings.
- Not verified: needs a restart to show, and a look on the phone. Font is still Android's.

## 13-06 Standalone launcher
- `system/Privilege.kt`: whether GoStupid is part of the system. When it isn't: permissions are asked for
  once at first start (and from Settings → Android), switches it can't flip open Android's own switch, the
  keyboard row opens Android's keyboard list, and the wallpaper and theme are left alone.
- `./gradlew assembleRelease -Pstandalone` builds the same code without `testOnly`, so it installs by tapping.
- On another phone: the phone's own lock screen stays; no direct fingerprint, no lockdown; Wi-Fi/Bluetooth
  pages inside GoStupid can list but not always connect.

## What can't be done in the app
- **RCS**: there is no way for any app but Google Messages to send or receive RCS on Android; carriers and
  Google have not opened it.
- **The lock screen at first boot**: that screen is Android's and it is what unlocks the phone's encrypted
  storage; no app runs before it. It can be restyled (black, Outfit, ring) in the OS build, or removed only
  by having no PIN at all. → OS kit, next OS build, with the fingerprint permissions and boot animation.

## Carried forward
- Phase 14 Messages, wider: MMS (pictures, group texts); other apps' messages through their notifications
  (read and reply while the notification is live; no history, no media).
- Phase 15 Talk to it: on-device speech-to-text (whisper.cpp, same toolchain as the model), spoken replies.
- Deeper pages in the new look (map sheets, in-call, Contacts, Clock, Calculator, Markets).

## Not verified on a phone
All of 0.35.0. In particular: the note editor with the real keyboard, key size in the hand, the quality of
corrections in real typing, the black theme after a restart, and the launcher build on the Phone (4a).

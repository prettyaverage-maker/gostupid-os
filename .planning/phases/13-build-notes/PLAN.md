---
phase: 13
name: Build notes from the phone
branch: prototype/together
status: in_progress
started: 2026-12-07
depends_on: [11, 12]
---

# Phase 13: Build notes from the phone

## Source
The user's own "Build notes" note, written on the phone running 0.34.0 (2026-12-07), plus:
"how can I make this an apk launcher for my other phone?" (a Nothing Phone 4a on stock Android).

> I want this to be the smartest dumb phone. The best tools are the ones you have on hand and easy to access.

## The notes, and what happens to each
| # | Note | Disposition |
|---|------|-------------|
| 1 | Predictive text on keyboard | 13-04: suggestion strip (completions, typo fixes, your own words) |
| 2 | Weird bug that doubles up note lines | 13-01: caused by a note being many text fields; one field fixes it |
| 3 | Keyboard hard to use, probably size | 13-04: taller keys, no dead gaps between them |
| 4 | RCS text and MMS? | RCS: not possible for any app but Google's. MMS: phase 14 |
| 5 | Telegram, WhatsApp, Messenger in one messages app? | Phase 14: possible through their notifications, with limits |
| 6 | Remove the stock lock screen on first boot | OS build only: that screen is what unlocks the phone's storage. Restyle it in the OS kit |
| 7 | AI search not smart enough (directions, texting) | 13-03: wider rules, names found loosely, directions go straight to the route |
| 8 | Talk to it, like a personal Siri or Gemini | Phase 15: on-device speech (whisper.cpp), spoken replies |
| 9 | Maps should go to current location on opening | 13-02 |
| 10 | Use the LineageOS settings, in our black and white look | 13-05: black system theme switched on from the app, ANDROID SETTINGS → in Settings |
| 11 | Tools easier with one hand (new note is top-left) | 13-02: actions at the bottom, lists stack up from the thumb |
| 12 | Icons instead of TEXT HEADING TO-DO BULLET; typed text stays on screen | 13-01 |
| 13 | New paragraphs are separate; select all stays in one paragraph | 13-01: one field for the whole note |
| + | APK launcher for the other phone | 13-06: a standalone build that behaves without system privileges |

## Tasks
### 13-01 Notes as one page
- `together/NoteText.kt`: a note's body as one piece of text. Lines carry their kind as a marker at the
  start (heading, bullet, to-do, done). Pure functions for blocks ↔ text, return on a list line, the
  shortcuts, setting a line's kind, toggling a to-do. Tested.
- `together/Notes.kt`: the editor is a title and ONE text field. Markers are styled, not shown; to-do rings
  are drawn and tappable. Select all, cursor movement and scrolling work across the whole note; the line
  being typed stays above the keyboard. Kind icons, back, pin and delete sit at the bottom.

### 13-02 One hand, and the map where you are
- Notes list and Messages inbox stack upward from the bottom with their + action underneath.
- Conversation: back and call move down beside the reply field.
- Map: on opening, go to where you are at street zoom as soon as the phone knows.

### 13-03 Say it, smarter without the model
- Texting: "tell/ask/let … know", "send … a text", "message … saying", "reply to …"; names matched by
  first name, full name or a near miss. No message given: open the conversation.
- Directions: more ways of asking; saved places by name; the map searches and opens the best match's
  route instead of stopping at a list.
- When a sentence isn't understood and the model isn't on the phone, say so once with the way to get it.

### 13-04 Keyboard
- Bigger keys: taller rows, every touch lands on the nearest key.
- `keyboard/Predict.kt`: word list with frequencies (AOSP LatinIME English, Apache 2.0), completions,
  near-miss corrections weighted by key distance, words you use learned on the phone. Strip of three above
  the keys. A typo is fixed on space; backspace straight after puts back what you typed. No strip in
  password fields or where the app asks for none. Settings toggle.

### 13-05 Android's settings in black and white
- Dark + LineageOS black theme + the monochrome palette applied from the app (privileged only).
- Settings → ANDROID SETTINGS → opens the phone's full settings.

### 13-06 Standalone launcher APK
- Detect whether GoStupid is a system app. When it isn't: the phone's own lock screen is used, switches
  open Android's own panel where they can't be set directly, nothing privileged is attempted.
- A second APK from the same code without testOnly, installable by tapping it.

## Success criteria
- A note is one selectable, scrollable text; no doubled lines; ticking a to-do still works.
- Every primary action in Notes and Messages is in the bottom third of the screen.
- "tell maya im running late", "navigate home", "coffee near me" each produce the right suggestion in tests.
- Typing "teh " gives "the "; the strip offers completions; all in tests.
- Tests pass; both APKs build and are signed.

---
phase: 14
name: Stream home
status: in_progress (14-01 done; 14-02 to 14-06 to come)
updated: 2026-12-08
version: 0.37.0 (os and launcher release builds)
tests: 173 (os) + 4 (launcher) passing
---

# Phase 14 Summary (so far)

## 14-01 The type-first home: done
Built from sketches 001-B, 002-B and 003-B (`.planning/sketches/`).

- **`together/Stream.kt`** (pure): `stream()` gives the home screen's rows, oldest first so the newest
  is lowest: recent texts, missed calls from the last day, a running timer. Each has a mark for where it
  came from (SMS, CALL, CLOCK) and a dot if it is waiting. `momentChips()` is what fits right now: a
  waiting text's short answers and a call to its sender; a missed call's call-back; the wi-fi switch when
  there is no connection; stopping a running timer. `toolChips()` is the tools in an order that never
  changes, then `more`. `chipRow()` puts the moment first, or, when something is typed, what it could mean
  with the first chip being what return runs.
- **`together/TogetherHome.kt`**: the home is now the say-it line, the stream, and the chip row. The
  what-needs-you card, its pager and the word list are gone, with the code that moved a tool's name up to
  the top line. A tool opened from a chip takes the screen (it fades and rises in on the same spring) and
  back returns to the stream. Typing swaps the stream for what return will do, in large.
- **Keyboard always there**: whenever the home screen is at rest (no tool open, not locked, not covered by
  the controls or the drawer) the say-it line takes focus and shows the keyboard. After something is done
  from the line without leaving home, the line clears and the keyboard stays.
- **A conversation takes the screen**: tapping a text or a missed call in the stream opens that person's
  conversation with their name in the top line (this was already how Messages opens a conversation).
- **Both apps**: the launcher's chips include mail and wallet, which open the phone's apps; its stream
  holds only what it can see (a timer), so it mostly says "Nothing new" until 14-03.

## One deliberate difference from the sketch
In sketch 002 a quick answer chip sent at once ("Sent to Maya: Okay"). On the home screen the chip only
says "Okay", not who it goes to, and the standing rule is that nothing is sent from the home screen. So in
the app the chip opens the conversation with the word written, and SEND is one more tap. Inside a
conversation (14-02) the same chips will send directly, where who they go to is on screen.

## Tests
- `StreamTest` (5): order and dots in the stream, the timer row, the moment leading the tools, the tools'
  fixed order, the other moments, that no chip sends, typing turning the row into matches.
- `TogetherTest`: home, a quick answer being written and not sent, a tool opening and closing, updated.
- `LauncherProductTest`: its chip row and the mail chip.

## Not verified on a phone
- The keyboard staying up: that it appears on arriving home, after unlocking, after closing a tool, and
  goes when the controls are pulled down. Robolectric has no keyboard.
- How the stream reads with real texts and names, and whether the chip row is reachable above the
  GoStupid keyboard's own strip.
- The wi-fi chip: it appears only when the phone has no connection at all.

## Next
- 14-02 quick replies and call-back as chips inside a conversation (one tap sends).
- 14-03 answers in place: headlines, weather (off until switched on; it sends rough location), a person, home.
- 14-05 other apps' messages in the stream through their notifications, GoStupidOS first.

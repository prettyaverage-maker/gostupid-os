---
phase: 13.2
name: The launcher's own screens
status: done (Play Protect result pending on the phone)
updated: 2026-12-08
version: 0.39.0 (os and launcher release builds)
tests: 167 (os) + 5 (launcher) passing
---

# Phase 13.2 Summary

## Decisions (user, 2026-12-08)
- The home screen stays the word list and what-needs-you card. The type-first stream home (phase 14,
  0.37.0) was withdrawn in 0.38.0.
- On the Google Android phone the launcher uses **GoStupid's own screens for Phone, Messages and
  Calendar**. Mail and the wallet stay the phone's own apps. Asked with the risks stated: Phone and
  Messages bring back the text and call-log access the first launcher build was probably blocked for, and
  GoStupid's Messages has no RCS.
- The slimmed-down launcher (0.36.0 or later) did install on the other phone.
- That phone's camera hole is in the middle of the top edge; the say-it line, designed to sit beside a
  corner hole, didn't work there. "Lean into it in the middle."

## What was built
- **Calls and texts are shared again.** The permissions and components for being the phone's calling and
  messaging app moved from `src/os/AndroidManifest.xml` back into `src/main`. What stays OS-only: device
  admin, the trust agent, system-only permissions, the radio and wallpaper switches, `testOnly`.
- **`Product.OWN_CALLS` / `OWN_TEXTS`** (true in both apps) replace `WHOLE_PHONE` wherever the question is
  "GoStupid's Phone/Messages, or the phone's app?". `WHOLE_PHONE` now only means lock screen, lockdown,
  role claiming and the keyboard takeover. Setting either constant to false in a `Product.kt` makes that
  word hand off again.
- **Launcher home**: phone, messages, calendar, mail, wallet, camera, notes, maps, music. The missed-call
  and unread dots and the what-needs-you card work there once it may read them.
- **Becoming the phone and messaging app**: the launcher can't take those roles itself. Phone and Messages
  show "MAKE IT THE PHONE APP →" until it holds them; Android grants the matching permissions with the role.
- **Calendar** (`calendar/Agenda.kt`, `CalendarScreen.kt`): the next two weeks from Android's calendar
  store (whatever accounts the phone syncs, Google included), today first, all-day things before timed
  ones, what's over today left out, an empty today saying so. Tap an event for where and which calendar.
  Read only: + NEW EVENT and CHANGE IT → open the phone's calendar app. `READ_CALENDAR` only.
- **A camera hole in the middle** (`together/Halo.kt` `holeIsCentred`, `TogetherHome.kt`, `ScreenShells.kt`):
  when the hole is within the middle third of the top edge, the clock sits left of it and the battery
  right, and the say-it line is centred underneath with the whole width to type in. An opening tool's name
  lands centred on it. Every other screen's top line does the same, with the back arrow at the left of the
  title row. A corner hole is laid out exactly as before. `HoleOverride` lets tests place the hole.

## Verified here
- OS APK: same ID and key; its permission list gained only `READ_CALENDAR` (from the shared manifest;
  the OS has no Calendar word, so it is never asked for).
- Launcher APK: `com.gostupid.home`, its own key; 13 more permissions than 0.38.0 (calls, call log, texts,
  contacts writing, calendar reading). Still nothing for device admin, other apps' notifications,
  accessibility, drawing over apps, or system signatures.
- Tests: `LauncherProductTest` (5) covers the manifest limits, words and hand-offs, home, the centred
  hole (layout assertions and screenshots), and the agenda.

## Not verified
- **Whether Play Protect accepts this update.** If it refuses, 0.38.0 stays installed and working.
- Phone and Messages on a Google phone: taking the roles, an incoming call's screen, sending a text.
- The Phone (4a)'s real hole size and height: the layout reads them from the screen, but only screenshots
  with a stand-in hole were checked.
- Calendar against a real synced account.

## Known gaps
- GoStupid's Messages cannot do RCS; conversations that were RCS chats in Google Messages become plain texts.
- The OS has no Calendar word (a GoStupidOS phone has no synced accounts unless one is added).
- Mail would need GoStupid to sign in to the account and hold access to it: not built, by choice.

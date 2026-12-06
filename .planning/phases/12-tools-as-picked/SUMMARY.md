---
phase: 12
name: Tools as picked
status: done
updated: 2026-12-06
version: 0.34.0 (release build)
tests: 149 passing
---

# Phase 12 Summary

The five tools now match the variations picked from `09-together-halo/tools.html`:
**phone C · messages A · notes B · camera A · maps B**.

## What was built
- **Shared pieces** (`together/ToolKit.kt`): `Look` (colours and type), `ListRow` (name, small line, time, one
  red dot), `WordAction`, `Dot`. Phone, Messages, Camera and the map's search all draw from it.
- **Phone C** (`phone/PhoneScreen.kt`, `phone/Dial.kt`): opens on the keypad. Digits also spell names
  (6-2-9 finds Maya; a later word counts, so 2-4-3-6 finds Chen), then match numbers in contacts and in the
  call log. With nothing typed the rows are recent calls, one per person, the missed one dotted. The best
  match sits nearest the pad. Tap a row to call, hold it to text. CALL names who it will ring ("CALL MAYA →")
  while the digits are too few to be a number; a full number is dialled as typed. DELETE takes a digit, held
  it clears. Hold 0 for +.
- **Messages A** (`messages/MessagesScreen.kt`): + NEW MESSAGE, then the inbox with a dot on unread threads.
  A conversation slides in: theirs outlined, yours filled, the time said once per stretch (15 minutes),
  "Reply to Maya" at the bottom with SEND →. The person's name is in the top line only. Sending, the pending
  bubble's rise, retry and time order are unchanged from 10.2.
- **Notes B**: already the list of notes with + NEW NOTE; unchanged.
- **Camera A** (`camera/CameraScreen.kt` `CameraCard`, `CardRoll`): rounded viewfinder in the card; FLASH ·
  zoom stops · MONO; last photo · shutter · FLIP. The roll opens in the same card (swipe across, DELETE →
  SURE?). No FULL → and no second screen. The lock screen keeps the full-screen camera.
- **Maps B** (`maps/Panels.kt`, `MapsScreen.kt`): explore is the bare map. Home · n min and Work · n min sit
  top-left (drive times asked once per opening); "Where to?" is at the bottom on a strip that rounds off the
  map above it. Searching keeps the field there with results stacking upward; places nearby (coffee, food,
  petrol…) are words above the field.
- **Fixes on the way**: back inside the map now steps back (search → map, place → results) instead of closing
  the tool, because the map registered its back handling where the home gesture couldn't see it. Tools no
  longer inherit the status-bar inset inside the card.

## Tests
- `DialTest` (6): T9 spelling, recents once per person, digits to names, digits to numbers, who CALL rings,
  time stretches in a conversation.
- Screenshots re-recorded: `30-phone-keypad`, `31-phone-recents`, `36/37-messages-*`, `39-camera-card`,
  `10/11-maps-*`, and the home screen with each tool open.

## Not verified on a phone
- All of it: the look is from screenshots, the behaviour from tests. In particular the keypad's feel, the
  in-card camera preview's cropping, and the map chips' drive times (two route requests per opening).

## Left for later
- The map's deeper sheets (results, place, route preview, navigation) still wear the older look.
- In-call screen, Contacts, Clock, Calculator, Markets, Wi-Fi list in the new look.

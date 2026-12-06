---
phase: 12
name: Tools as picked
branch: prototype/together
status: in_progress
started: 2026-12-06
depends_on: [10.2, 11]
---

# Phase 12: Tools as picked

## Objective
Rebuild the five tools to the variations chosen from `09-together-halo/tools.html`, in the locked look
(Outfit, black, no dividing lines, word actions, the tool's name only in the top line, the whole tool
in place with no second screens).

## Decisions (user, 2026-12-06)
**phone C · messages A · notes B · camera A · maps B**

| Tool | Pick | What it means |
|------|------|---------------|
| Phone | C · Keypad first | Opens on the keypad. Numbers also spell names (6-2-9 finds Maya), so the pad dials and searches at once. Best matches sit above the pad; tap one to call. DELETE / CALL → underneath. |
| Messages | A · Inbox | A plain inbox, unread marked with a dot. Tap someone for the whole conversation with the reply field at the bottom. + NEW MESSAGE on top. |
| Notes | B · Several notes | A list of notes, newest on top, + NEW NOTE. Already how Notes works since 10; no change. |
| Camera | A · In the card | Rounded viewfinder inside the tool, zoom stops, shutter, last photo. Complete in place: flash, mono, flip and the roll, with no FULL → link. |
| Maps | B · Map first | Opens on the map where you are. Home and Work are chips on the map with travel times; the search field sits at the bottom by the thumb. |

## Tasks
### 12-01 Shared pieces
- `together/ToolKit.kt`: the colours, type and the few shared rows the tools use (list row with dot,
  word action, underlined action), so the five read as one hand.
- Tools no longer inherit the status-bar inset inside the card (the top line already clears it).

### 12-02 Phone C
- `phone/Dial.kt`: pure T9 matching (`t9`, `dialMatches`) over contacts and recent calls. Tested.
- `phone/PhoneScreen.kt` rewritten: matches above, number, keypad, DELETE / CALL →. Empty pad shows
  recent calls, missed ones marked. Tap a match to call; hold to text.

### 12-03 Messages A
- `messages/MessagesScreen.kt` rewritten in the look: inbox rows with one red dot for unread,
  + NEW MESSAGE, conversation as bubbles (theirs outlined, yours filled), reply field at the bottom,
  SEND →. Sending, the pending bubble's rise, retry and time order are kept from 10.2.

### 12-04 Camera A
- `camera/CameraScreen.kt`: a card layout for the tool (the lock screen keeps the full-screen one).
  Viewfinder, FLASH · zoom stops · MONO, last photo · shutter · FLIP. The roll opens in the same card.

### 12-05 Maps B
- `maps/Panels.kt`, `MapsScreen.kt`: explore is the bare map; Home · n min and Work · n min chips top-left;
  "Where to?" at the bottom. Searching keeps the field at the bottom with results above it.

## Success criteria
- Each tool matches its picked variation in screenshots and does its job without leaving the home screen.
- T9: 629 finds Maya; 0412 finds the number; an empty pad shows recents. In tests.
- All existing tests pass; release APK built and signed with the platform key.

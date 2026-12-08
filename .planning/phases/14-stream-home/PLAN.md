---
phase: 14
name: Stream home
branch: prototype/together
status: set_aside
started: 2026-12-08
depends_on: [13.1]
---

# Phase 14: Stream home

> **Set aside, 2026-12-08.** Slice 14-01 was built and shipped as 0.37.0. After seeing it the user
> preferred the previous home (the tool words and the what-needs-you card), so 14-01 was reverted in
> 0.38.0. The code is in git history (commit 0318afe) and the three sketches stay in `.planning/sketches/`.
> The ideas that don't depend on the type-first layout (answers in place, quick replies inside a
> conversation, other apps' messages) can still be built onto the word-list home if wanted.

## Objective
The home screen becomes type-first: things come to you in one stream and you answer from there, instead
of going into tools. Inspired by the original Blloc phone's home; kept in GoStupid's own look.

## Decisions (user, 2026-12-08, from `.planning/sketches/`)
| Sketch | Picked | Means |
|---|---|---|
| 001 stream-home | **B: Type first** | The keyboard and a chip row are always there. The stream fills the screen above them. The tool words leave the home screen and become chips. |
| 002 chip-row | **B: The moment leads** | What fits right now comes first in the row (a reply, a call back, the wi-fi switch), then the tools in a fixed order. Typing turns the row into what you might mean; the first chip is what return runs. |
| 003 conversation-in-place | **B: Takes the screen** | A conversation takes everything above the keys with the name in the top line. One conversation per person, each message marked with the service it came through. |

Absorbs the old phase 14 ("Messages, wider"): MMS and other apps' messages become slices 14-05 and 14-06.

## Slices
### 14-01 The type-first home (this slice)
- `together/Stream.kt` (pure, tested): what's in the stream (texts, missed calls, a running timer),
  oldest first so the newest sits lowest; and the chip row: the moment's chips, then the tools.
- `together/TogetherHome.kt`: say-it line, stream, chip row. The say-it line holds the keyboard open
  whenever the home screen is at rest. Tools open from chips and take the screen as before. The
  what-needs-you card and the word list are removed.
- Typing: the stream gives way to what return will do; the chips are the alternatives.
- Both apps: on the launcher the chips include mail and wallet, and the stream holds only what the
  launcher can see.
- **Not changed, on purpose:** nothing is sent from the home screen. A quick reply chip on the stream
  opens the conversation with the words written; inside a conversation the same chips send.

### 14-02 Quick replies and call-backs inside a conversation
- Chips over the reply field: Okay, On my way, Call you later, call <name>. One tap sends.

### 14-03 Answers in place
- Headlines from news feeds you choose (RSS, no account). Weather from a free forecast service; it is
  sent the phone's rough location, so it is off until switched on. A person: last messages and CALL / TEXT.
  Home: the way home with its time.

### 14-04 More moments
- The way home with its time in the evening, the next alarm, the train you take. Each is a rule that can
  be switched off.

### 14-05 Other apps in the stream (GoStupidOS first)
- A notification listener: messages and ride or delivery updates from other apps land in the stream with
  a service mark. Reply while the notification is live; afterwards the row opens the app. No history.
- The launcher gets this only if the user accepts that notification access is something phones block
  sideloaded apps for.

### 14-06 MMS
- Pictures and group texts in a conversation.

## Success criteria (14-01)
- Home shows the stream newest-lowest, the chip row, and no word list; opening a tool from a chip works
  as before and back returns to the stream.
- With a text waiting the row starts with its replies; offline it starts with the wi-fi switch; tools
  follow in the same order every time. In tests.
- Nothing is sent by tapping anything on the home screen. In tests.
- Both apps build; OS and launcher suites pass.

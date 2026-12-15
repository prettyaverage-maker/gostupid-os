# Phase 16 — Paper and dots

**Asked for (2026-12-14):** a new look and nine new interactions, worked through on a design canvas
one screen at a time, each going into the OS once it is agreed.

Canvas: https://claude.ai/artifact/26U3J1WEUcNYMHy6DjeTYv (ten boards, 2026-12-14). What is in the app
so far is in the Slices table at the end; how each slice is built is in `16-BUILD.md`.

## Where it comes from

- **The map.** A map drawn in dots that unfolds from a card: a post by raf (@rafcespedes), seen as three
  screenshots the user sent. Taken: the idea (land as a field of dots, coast as a run of dots, a dashed
  route, plain place dots with labels, a title block with a scale, a fold). Our map is drawn from our own
  data; nothing of theirs is copied.
- **The look.** The "Tidewatch" card concept: a post by Aditya Sur (@AdityaSur11), five screenshots from
  the user. Taken: capital typewriter labels and two-column tables, numbered cards, data drawn as dots
  and round-ended bars, hairlines inside cards, one soft red light. Not taken: its layouts, names or marks.
- **The interactions.** Nine blocks from Bencho, pasted by the user: huddle, wake slider, label input,
  slide to confirm, checklist, search, create menu, pull to refresh, now playing. MIT, Copyright (c) 2026
  Lorenzo Cabra (checked in the public repository; notice kept in `licenses/Bencho-MIT.txt`). They are
  React; here they are ported to Compose by hand, keeping their numbers where the numbers are the point.
  The Bencho name and marks are not used.

## What goes where

| Board | Screen | What changes | Block |
|-------|--------|--------------|-------|
| 01 | Home | What-needs-you becomes a numbered card with a small table; a second card, "This week", shows pick-ups hour by hour in dots; the halo by the camera is a ring of dots | — |
| 02 | Maps | The map in dots; opens by unfolding from a card; place card with a table; search grows from a lens | search |
| 03 | Call | The people in the call as a room, each drawn in dots, the one talking moves; mute, keypad, speaker, add, more; END CALL is the one red thing | huddle |
| 04 | Incoming call | Rings of dots around the caller with the red light behind; slide to answer; DECLINE and TEXT INSTEAD stay words | slide to confirm |
| 05 | Messages | Search grows from a lens by the thumb and filters as you type; the waiting dot glows | search |
| 06 | Note | To-dos tick with a drawn tick and a rule through the words; one Add pill opens to text, heading, to-do, bullet | checklist, create menu |
| 07 | Controls | Brightness and volume are rows of bars that leave a wake when dragged fast; now-playing bar | wake slider |
| 08 | Music | The bar by the thumb opens in place into the player; play and pause are one mark changing shape | now playing |
| 09 | Markets | The portfolio card pulls down to refresh; the line can be read back by touch; 1H, 4H, 1D | pull to refresh |
| 10 | Wi-Fi | The password field's label lifts into its top edge | label input |

Not on the canvas yet: lock, keypad and recents, contacts, a conversation, camera, clock, calendar, the
other settings pages, the app list, the keyboard.

## The look, in numbers

Ground `#000000` (unchanged). Card `#111111`, corner 28. Well `#161616` to `#1c1c1c`. Ink `#f4f4f4`,
grey text `#8c8c8c`, hairline `#262626`, red `#ff453a` with a soft glow. Outfit for names and titles;
JetBrains Mono capitals, 10 to 13, wide-spaced, for labels, tables and word actions. Things you press are
at least 44 high.

## The map

On GoStupidOS the map is drawn in dots by its own style, so it works on every Android version: land is
a pattern of one dot per 8dp cell, green a denser one on the same cell, the coast and the roads lines
of round dots, water empty, motorways and bridges thin solid lines, buildings gone. Proven on
2026-12-14 in a browser and with the map engine's own core: `sketches/005-dot-map-style/`.

Between whole zoom levels the engine stretches patterns and dashes, so the map rests on whole levels:
a pinch that ends between two eases to the nearer one. Near Sydney those are close to round scales
(zoom 12 is about 1 : 100 000).

`sketches/004-paper-and-dots/dotmap.mjs` is the offline rule that drew the canvas's map of the harbour.
The launcher's Google map takes colours and line weights only, so it cannot be drawn in dots.

## Decided without asking (to confirm on the canvas)

- Black stays. The reference cards are light; ours are near-black on black.
- Hairlines appear inside cards only. The page itself still has no dividing lines.
- People are drawn as a dot pattern made from their name. No photos.
- Showing who is talking needs the level of the call's sound. OS build only, levels only, nothing kept.
  Not built until the user says yes.
- "This week" counts unlocks itself; no special permission.
- When every to-do in a note is ticked the rows fall into a heap for three seconds, then stand up again,
  still ticked.
- Markets shows up and down by sign, not colour. Red still means only "waiting" (and END CALL).

## Slices

| # | What | Status |
|---|------|--------|
| 16-01 | Kit: the numbers above as tokens, the card and table, the ring of dots, and the nine blocks as Compose pieces with tests | built, not yet tried on a phone: `paper/Paper.kt` (tokens, card, header, table, hairline, red light, ring of dots) and the wake slider. The other eight blocks are built with their screens, 16-03 to 16-05 |
| 16-02 | Home and Controls | built, not yet tried on a phone |
| 16-03 | Call and Incoming call | planned |
| 16-04 | Note and Messages | planned |
| 16-05 | Music, Markets, Wi-Fi | planned |
| 16-06 | Maps in dots, with the fold | planned |

Order is the user's to set from the canvas.

## Decided while building 16-01 and 16-02 (to confirm on a phone)

- The red light is only on a card that is waiting (a missed call, a new message), as the dots beside the
  tool names are. A note and the way home are cards without one.
- When nothing needs you the first card still says so ("Nothing new"); "This week" is the card after it.
- "This week" is the last seven days ending today, not Monday to Sunday. An hour before counting began,
  or still to come, is left blank; a tiny dot means an hour that was counted and had none.
- Cards are all as tall as the tallest, so the names under them never move, and what you can do sits
  at the card's bottom edge, the same place on every card. With more names on home than there is room
  for at 44dp each, the cards drop their tables and the week keeps to one line.
- The halo's second, inner ring shows only while something needs you, as on the Home board. The outer
  one turns in steps about twenty times a second, in a small layer of its own.
- The line beside the camera hole starts 24dp past the hole (it was 16dp), clear of the rings. The "›"
  before "say it" and the "‹" back arrow stay.
- A wake slider takes the value when a sideways drag begins or on a tap that stays put, not on
  touch-down: a swipe up across it has to close the panel. Volume moves in the phone's own steps.
- Controls keeps its auto-brightness row and the arrow on ALL SETTINGS; its header says CONTROLS with no
  number, since nothing is being counted there. The PLAYING row waits for 16-05.
- Word actions everywhere are now the boards' type (medium, 0.2em) and 44dp high; one too long for its
  place wraps instead of losing its end.

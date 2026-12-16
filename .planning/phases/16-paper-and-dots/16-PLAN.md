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
| 16-03 | Call and Incoming call | built, not yet tried on a phone |
| 16-04 | Note and Messages | built, not yet tried on a phone |
| 16-05 | Music, Markets, Wi-Fi | built, not yet tried on a phone |
| 16-06 | Maps in dots, with the fold | built, not yet tried on a phone |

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

## Decided while building 16-03 (to confirm on a phone)

- The room draws what the phone reports: you, and one person for each call that has not ended. Two
  calls are two people, the held one dimmed with ON HOLD under them; nothing joins them into one call.
- Nobody is ever shown as talking, because nothing listens to a call. A face ripples only while a call
  you placed is still ringing, and the caller's while an incoming one rings. Tests pin that no manifest
  holds RECORD_AUDIO or MODIFY_AUDIO_SETTINGS and that no code opens the microphone.
- The fifth key is HOLD: the board's MORE has nothing behind it. The card's headers say CALL and
  INCOMING with no number, since nothing is being counted.
- With two calls the title is first names side by side ("Marcus and Toni") and the table is about the
  call in front. LINE (Mobile, Work) is what the address book calls the number, LAST SPOKE comes from
  the call log, and neither is drawn when it is not known. "Call ended" says who it was with.
- With the keypad open the pad takes the room's and the table's place in the card, and the title
  becomes what you have typed.
- ADD is the add-call there already was. On a locked phone it asks Android to unlock first, and the
  keypad opens only once that has happened; ADD is not hidden.
- TEXT INSTEAD is offered only when the phone is unlocked, the caller has a number, and no other call
  is going on (leaving for Messages would put that call's keys out of reach). It declines, then opens
  an empty message to the caller. Nothing is sent.
- Slide to answer answers when it is let go within 1dp of the end of its track, not on reaching it; a
  touch the system takes away does not answer. If "Answered" is left standing with the call still
  ringing, it puts itself back after 1.9 seconds to be tried again. The phone's own back swipe is kept
  off the slide.
- The call screen now runs round the camera hole like every other screen, with the halo's rings, and
  its top line has no back arrow: there is nowhere to go back to.

## Decided while building 16-04 (to confirm on a phone)

- A note is still one text field. Its to-dos are drawn over it from the text's own layout: the box
  fills and ticks, a rule crosses the words and they fade to 0.42, all from one number per to-do on
  the checklist block's spring. That spring is quicker than the board's four transitions: the box
  answers at once, the words are crossed out in about a tenth of a second, and all is still in about
  four tenths.
- To-do lines keep the note's own line height (18sp type on 28sp lines, the board's paragraph size
  near enough), not the board's 44dp rows: one text field has one line height. A box answers a press
  within 22dp of its middle each way; between two close to-dos the nearer box takes it.
- The heap fall when the last to-do is ticked is left out. In one text field, with the cursor and
  typing live under it and to-dos mixed with other lines, it could not be done well.
- The Add pill sits where the four icons were, after ‹ NOTES. Open, the panel covers PIN until it
  closes. The kind of the line the cursor is on is marked in it with a faint wash, as the lit icon was.
- The note's header says NOTE and, when it has to-dos with words, how many are done ("1 / 4 DONE").
  SURE? after DELETE is no longer red: red is for waiting.
- The inbox still stacks up from the thumb, the latest lowest, as asked for in phase 13; the board
  lists from the top. The line saying how many are waiting stays at the top ("NONE WAITING" when
  none are). ARCHIVED stays at the right of the bottom row; NEW MESSAGE is beside the lens, without
  the "+".
- The lens finds among every conversation, not only the ten on show, by name or by what was said
  last, ignoring case. Accents are letters of their own, as everywhere else in the app. What it finds
  still comes ten at a time, and SHOW MORE counts the rest it found. Nothing found says the board's
  "No one here by that name."
- Where a conversation is kept is SMS for texts from the phone's own store, and the app's name for
  one another app's notifications brought in. It is not searched.
- The lens grows on the search block's spring with its knob at 10 of 100, which is the board's
  curve: about 4dp past on a phone's width. Shut, it is never drawn narrower than a circle. Back
  closes an open lens or Add menu before anything else.
- Search fields elsewhere (Contacts, Music) take the open lens's look.

## Decided while building 16-05 (to confirm on a phone)

- Music has no Playing tab: the bar by the thumb is on every page and opens in place into the
  player. Everything the old player did is there: skip or a podcast's jumps, seeking along the open
  rail, shuffle and repeat at the ends of the transport, where it plays between the times. A problem
  with the Spotify app, and RETRY, is said at the foot of the page. No heart: the app cannot save a
  song with the access it has.
- The bar in Controls is Music's bar, shut, at Music's sizes (the Controls board drew it a little
  smaller, with a grid of dots for a sleeve). Its buttons work in place; pressing the bar goes to Music
  with the player open, as the PLAYING row went to the player.
- The day's line comes from the same chart request with range=1d&interval=5m. The whole day is counted
  from the close the day before, as the watchlist is; 1H and 4H from their own first price. Out of
  trading hours the spans say "last hour" and "last 4 hours", and the day is "today", "yesterday" or
  its weekday. The portfolio's line is drawn only when every holding's day has come.
- The pull commits when the card has come 58dp (about 65dp of finger past the touch slop), not on
  release; the ring holds still for a phone with animations off. A failed refresh says so under the
  card, with the time of the prices shown, and keeps them.
- A watchlist symbol is pressed to show it on the card (only without holdings), marked with a faint
  wash. Up and down are signs only: the board's grey for a fall is not kept.
- The Wi-Fi card shows security and signal. The app does not know a network's band, so no band.
  Security reads WPA for what the app calls WPA (it includes WPA2), WPA3, open or enterprise.

## Decided while building 16-06 (to confirm on a phone)

- The style the app loads is `assets/map/gostupid-dots.json`, sketch 005's as it stands; the old dark
  style is gone. The two pattern images are drawn at the screen's density (an 8dp cell rounded to whole
  pixels) and handed over with the style.
- Whole zoom levels: wherever the map stops between two, with no finger down, it eases to the nearer in
  about a quarter of a second. It waits while the app itself is moving the camera to follow you. Fitting
  a route uses the level below the fit; one place, and opening on you, is level 15 (it was 15.5).
  Following a drive is 17, 16 above about 43 km/h and 15 above about 79; on foot or a bike 17. Between
  those it travels a level a second.
- The route is the sketch's: 3dp of white dashes on 9dp of black; the other routes thinner and fainter;
  a walk to a stop a run of grey dots. A tap within a thumb's reach of a dot or a dashed line counts.
  The place in hand is the board's white pin. You are a white dot whose ring goes out every 2.4 seconds
  (twenty steps a second, still when the phone asks for stillness, the map is folded or a journey is
  on), and a white arrowhead when moving.
- The title block's name is the town, suburb or city label nearest the middle of what the panels leave
  clear, asked of the map once a second; with none on the map there is no name. The kind is "Map" until
  a way of travelling is in use, then Driving, Walking, Cycling or Transit map. North is pressed to
  turn the map north up (it replaces the compass button). The block and FOLD are on the map, the
  results, a place and a route; not while searching or on a journey.
- Folded, the card's picture is a window onto the live map itself, 256 by 150dp, not a small copy of the
  whole map as the board drew: nothing is scaled. The flap is a still strip and does not swing.
  Back while folded leaves Maps.
- Home and Work sit under the title block as two small pills. "My location" is a round key opposite
  the lens, and the credit is under it.
- The route preview is one card at the foot: where to, the four ways as words, the routes, then START,
  STEPS and BACK. A place's card has DIRECTIONS, CALL (when it has a number), HOME, WORK and CLOSE.
  Its table shows address, hours and phone, each only when known.
- The journey's own screen keeps its arrangement, with the new colours, type and rounder keys.
- The launcher on Google's map: the same cards, lens and title block (scale from Google's camera, no
  place name since Google's map cannot be asked what it shows), our white dot and pin. It is not in
  dots, does not rest on whole levels, and does not fold: folded, the cover would hide Google's mark
  while its map still showed. Built without a Google key the launcher has the OS map, dots and fold.

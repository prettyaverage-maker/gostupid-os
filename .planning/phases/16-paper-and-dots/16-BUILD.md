# Phase 16 — how to build it

For whoever builds a slice, starting cold. Read this file, then `16-PLAN.md`, then the board(s) for
your slice in `canvas/`. The user's instruction (2026-12-14): "build all screens as an overhaul of the OS".

## The project in a paragraph

GoStupid is a black-and-white dumbphone experience built two ways from one codebase: **GoStupidOS**
(flavor `os`, a privileged system app that is the whole phone on a Nothing Phone 1) and **GoStupid
Launcher** (flavor `launcher`, an ordinary home app). Kotlin, Jetpack Compose, one activity
(`MainActivity`). Code package `com.gostupid.launcher`, sources in
`app/src/main/java/com/gostupid/launcher/`; per-flavor code in `app/src/os/…` and `app/src/launcher/…`,
joined by `Product.kt` (`WHOLE_PHONE`, `OWN_CALLS`, `OWN_TEXTS`, `words`, …). Branch `prototype/together`.
Version stays 0.44.0 until the finish; do not bump it.

Existing pieces to reuse and change in place rather than copy: `together/ToolKit.kt` (`Look`, `Dot`,
`ListRow`, `WordAction`), `ScreenShells.kt` (`TopLine`, `Section`, `SettingRow`, `SignalBars`),
`ui/Common.kt`, fonts `Outfit` and `Mono` in `GoTheme.kt`, the camera-hole halo in `together/Halo.kt`.

## Commands

Run from the repo root. Each suite takes many minutes; always use `timeout` and clean up after.

```
timeout 2400 ./gradlew :app:recordRoborazziOsDebug ; pkill -f GradleWorkerMain
timeout 1200 ./gradlew :app:recordRoborazziLauncherDebug ; pkill -f GradleWorkerMain
```

Tests: `app/src/testOs` (203 before this phase) and `app/src/testLauncher` (23), Robolectric + Roborazzi,
plain-language test names. Screenshots are written under `app/screenshots/` and are committed. While
iterating, run one class with the unit-test task and `--tests`; run both whole suites before you commit.

## Rules that never bend

1. No keys or keystores in git. `app/signing/*` is ignored; do not print or copy what is in it.
2. The launcher never shows over a locked phone (`itNeverShowsOverALockedPhone`).
3. A text is never sent for the user from the say-it line or home: drafts only.
4. The `notify` package keeps exactly one listener, bound only by the system, and no network code.
5. No new permissions and no new network hosts unless your slice names them.
6. Nothing listens to call audio. The user has not said yes to it.
7. Never weaken a safety guard test to make it pass. Tests that only pin the old look may be rewritten.
8. The two X references are ideas only. Nothing of theirs is copied, and no other app's code is used.

## The look, in numbers

Ground `#000000`. Card `#111111`, corner 28dp, padding 20dp. Well `#161616` / `#1C1C1C`. Ink `#F4F4F4`.
Grey text `#8C8C8C`. Hairline `#262626`, inside cards only: the page itself keeps no dividing lines.
Faint marks `#454545`. Red `#FF453A`, used for "waiting" and END CALL only, with a soft glow.
Outfit for names and titles (card title 36sp medium, tight). JetBrains Mono capitals, 10 to 13sp,
wide-spaced, for labels, tables and word actions. Anything pressable is at least 44dp high.
A card header carries a number only where it counts something real (the home pager); elsewhere the left
label is the card's kind. Never draw a field the app cannot truly fill.

The boards in `canvas/` are the spec for layout, sizes and timings. They are HTML: `{{name}}` is a value
from `renderVals()` in the script at the bottom of each file; CSS px read as dp. Names, numbers and
prices on them are made up.

## Bencho ports

Nine blocks, MIT, Copyright (c) 2026 Lorenzo Cabra (`licenses/Bencho-MIT.txt`). Source to read (never
run): `/home/user/cabralorenzo/bencho/blocks/<folder>`; if missing,
`GIT_LFS_SKIP_SMUDGE=1 git clone --depth 1 https://github.com/cabralorenzo/bencho /home/user/cabralorenzo/bencho`.

| Block | Folder | Goes in |
|-------|--------|---------|
| Wake slider | `wake-slider` | slice 1 |
| Huddle | `huddle` | slice 2 |
| Slide to confirm | `slide-confirm` | slice 2 |
| Checklist | `checklist` | slice 3 |
| Create menu | `liq-create` | slice 3 |
| Search | `seek` | slice 3 |
| Now playing | `sound` | slice 4 |
| Pull to refresh | `pull` | slice 4 |
| Label input | `label-input` | slice 4 |

Port by hand to Compose in `app/src/main/java/com/gostupid/launcher/paper/`. Keep the numbers that are
the point (thresholds, curves, ratios) with a short comment saying why. First line of each ported file:
`// Ported from Bencho's "<block>" (MIT, Copyright (c) 2026 Lorenzo Cabra). See licenses/Bencho-MIT.txt.`
The Bencho name and marks are not used in the UI. Their rule for motion holds here too: elasticity is
feedback, never latency. The outcome happens at once; the settling is only a report of it.

## How to work

- Read the code you will change before you change it. Match its style: few comments, no new abstractions
  beyond what the slice needs.
- Keep logic that can be wrong (models, thresholds, bucketing, parsing) in plain functions or classes and
  unit-test it without Compose. Test behaviour through the UI as the existing tests do.
- Commit in small steps that build, staging named files only (`git status` first; never commit anything
  under `app/signing/`). If you run out of time, commit what builds and say exactly where you stopped.
- Commit messages: `feat(paper): …`, ending with these two lines, then `git push -u origin prototype/together`:

```
Co-Authored-By: Claude Fable 5.2 <noreply@anthropic.com>
Claude-Session: https://claude.ai/code/session_01SKRUnk9NjWNLERpSC4QVKe
```

- No version bump, no release APKs, no pull request, no files or questions to the user. Make the
  reasonable call and write it in your report.
- When done, set your slice's row in `16-PLAN.md` to "built, not yet tried on a phone".

## Slices

### 1 — the shared look, Home, Controls (boards `Main`, `Controls`)

A. `paper/Paper.kt`: `object Paper` with the colours and text styles above, and `PaperCard`,
`CardHeader(left, right)` with an optional slot on the left for the red light, `Table` (key to value,
key column about 96dp, with a way to pass a composable as a value), `Hairline`, `RedLight` (a soft red
disc drawn with a radial gradient, no blur effects, breathing gently) and `DotRing` (a ring of round
dots on a Canvas). Give `WordAction` a 44dp minimum height. The waiting `Dot` glows softly.
B. Halo: the rings by the camera hole are drawn as rings of dots, turning very slowly at rest. Every
existing `HaloEvent` reaction and the centred-hole behaviour stay. No new events.
C. Home (`together/TogetherHome.kt`): each "what needs you" item is a `PaperCard`: the red light on the
left of the header, "0N / 0M" and the item's kind on the right; the title; a quiet sub line if there is
something true to say; a hairline; a small table of fields the item really has; the existing actions as
word actions. Number tabs "01 02 …" under the card switch pages; swipe keeps working. The say-it line,
the tool words, typing and suggestions, and the launcher's home apps behave exactly as now.
D. "This week": always the last page of that pager. Pick-ups hour by hour for the last 7 days as a
7 x 24 grid of dots in four strengths, a tiny dot for an empty hour, the busiest hour in red, a
LESS/MORE legend, then TOTAL and BUSIEST (weekday). New `system/Pickups.kt` counts one pick-up per
unlock, on the phone only, trimmed to 8 days, with pure functions for the bucketing. On the OS hook the
app's own unlock path; on the launcher register `ACTION_USER_PRESENT` at runtime (no manifest receiver,
no permission). With no data yet the card says so instead of drawing an empty grid.
E. Controls (`QuickPanel.kt`): brightness is a `WakeSlider` with a mono label and the reading; add a
VOLUME one for media volume (AudioManager, no permission). `paper/WakeSlider.kt`: thin bars, solid up
to the value and faint after; each bar the value sweeps past takes energy from the drag's speed and
decays (`exp(-dt * 6.5)`, height `1 + e * 1.6`); the frame loop runs only while something is live; the
model is a plain class with unit tests; semantics of a slider. Leave the PLAYING row for slice 4.

### 2 — Call and Incoming call (boards `Call`, `Incoming`; `phone/InCallActivity.kt`, `phone/Calls.kt`)

A. `paper/Room.kt` from huddle: the people in the call in a row, each a `DotFace` (a 9 x 9 pattern of
dots in a disc made from a hash of the name, mirrored left to right) with the name under it. A person
joining grows in from 0.4 while the others move over on a spring; leaving is the reverse. Muted "You"
dims to 0.45. The face can ripple (`talking`) but nothing in the app sets it from sound: rule 6. While
a call is still ringing out, the other person's face may pulse; once connected it is still.
B. Call screen: a card with CALL and the running time in the header, the name(s) as the title, the room,
a hairline, and a table of what is truly known (number, when it started). By the thumb: round keys for
every function the screen has now (mute, keypad, speaker, add, hold) with mono labels, and END CALL as
the one red thing with dark text. Keep every existing behaviour.
C. Incoming: rings of dots pulsing outward around the caller's face with the red light behind it; a card
with the name, "is calling you" and a table of what is known; `paper/SlideToConfirm.kt` as "Slide to
answer": the white capsule grows with the finger, it commits only at the very end of the track, a short
release springs back, on commit it fills the track and says so, and the call is answered at that moment.
An accessibility action answers without the drag. DECLINE stays a word. TEXT INSTEAD (decline, then open
a new message to that number, nothing sent) only if the phone is unlocked; otherwise it is not shown.

### 3 — Note and Messages (boards `Note`, `Messages`; `together/Notes.kt`, `together/NoteText.kt`, `messages/MessagesScreen.kt`)

A. `paper/Checklist.kt`: one number per to-do drives the box filling (raw, so it overshoots a little),
the tick drawing (clamped), the rule crossing the words (clamped, starting a little later) and the words
fading to 0.42. Apply it to the to-dos in a note however the editor allows; the editor today is one text
field with styled lines, so this may be drawn over it from the text layout. When the last open to-do is
ticked the to-do lines fall into a heap for three seconds and stand up again, still ticked; unticking
during that time stands them up at once. If the fall cannot be done well in this editor, leave it out
and say so; the tick, rule and fade are the part that must be right.
B. `paper/AddMenu.kt` from the create menu: one "Add" pill by the thumb in the note's bottom row replaces
the four kind icons; it opens in place into a panel of Text, Heading, To-do, Bullet (width, height and
corner on one non-overshooting curve, rows arriving in a short stagger); a press anywhere else closes it.
C. Messages inbox: a header line with how many are waiting; `paper/Seek.kt` from search: a lens by the
thumb that grows into a field (a short press-in beat, then width on a spring, focus arriving with it),
filtering conversations by name and last message as you type; away with nothing typed closes it; NEW
MESSAGE stays a word beside it. The source of each conversation (SMS, Telegram, …) is a mono label.
Swipe to archive or delete, ten at a time and SHOW MORE stay exactly as they are.

### 4 — Music, Markets, Wi-Fi (boards `Music`, `Markets`, `Wifi`; `music/MusicScreen.kt`, `finance/`, `settings/WifiScreen.kt`, `QuickPanel.kt`)

A. `paper/NowPlaying.kt` from now playing: a bar that opens in place into the player. One number drives
every position and size (quart-out, about 460ms, never overshooting); the sleeve is the hinge; play and
pause are one mark changing shape; pressing elsewhere closes it. It replaces `MiniPlayer` in Music and the
PLAYING row in Controls, wired to the existing player. Album art in greyscale when there is some, a
dotted record when not. A heart only if the app can already save a song; otherwise none.
B. Markets: a card with the value, the change and a line for the day, for the portfolio when there are
holdings and otherwise for the watchlist symbol the user taps. `paper/Pull.kt` from pull to refresh: the
card follows the finger with resistance, a ring of six dots winds with the pull and commits at a distance
(not on release), then turns while prices reload. The line can be read back by touch (value and time,
continuous). 1H / 4H / 1D are tails of the same day with a pill that travels between them. The day's
series comes from the same price source the app already uses (same host; this is the one new request
allowed), parsed by a tested function on a recorded real answer. Up and down are shown by sign, not colour.
C. Wi-Fi password (`PasswordSheet`): a card with the network's name and what is known of it, and
`paper/LabelField.kt` from label input: the label is the placeholder until focus, then lifts into the top
edge while the outline parts under it from the middle; an eye shows or hides the password.

### 5 — Maps (board `Maps`; `maps/`, `app/src/main/assets/map/gostupid-dark.json`, `app/src/launcher/…/maps/`)

A. The OS map drawn in dots. This is already proven: read `.planning/sketches/005-dot-map-style/README.md`
first and start from its `dots-style.json` (same tiles, fonts and layer ids as the app's style;
`water-label` is still the first label layer) and `dots-style.images.json` (the two pattern images, as
dots in an 8dp cell, to draw into bitmaps at the screen's density and add when the style loads, before
anything draws). Add what the code draws itself in the same language: the route a dashed white line over
a black one, places plain white dots with labels, the position a white dot with a slow ring, never blue.
The map rests on whole zoom levels: when a gesture ends between two, ease to the nearer one; when
fitting a route or a place, use the whole level below the fit; following a drive uses a whole level.
Keep the pure parts (which level to rest on, the scale) in plain functions with tests.
B. A title block on the map: the place name (the nearest place label the map itself is showing, no new
request), the kind of map and its scale ("Driving map · 1 : 25 000"), a scale bar of a round distance
and north, computed from the real zoom and latitude (the formula is in the sketch's README).
C. The fold: Maps opens by unfolding from a card and FOLD puts it back; tapping the card unfolds it. The
map stays live and full-size underneath; the fold is a black cover above it with a card-shaped window
whose edges and corners move on one curve (no resizing of the map view). Folded, the map takes no touches.
D. Place card and the other map panels in the new look; search starts from the lens (`paper/Seek.kt`).
E. On the launcher with Google's map the dots are not possible; give it the same panels, title block and
our own white position mark instead of Google's blue one, and say plainly what differs.

## Report (under 300 words, plain text)

What you built, with file paths. The public API of everything new in `paper/`, one line per name with
its signature. Tests added or changed and the final counts for both suites. Anything that differs from
the board and why. Anything unfinished, or risky on a real phone.

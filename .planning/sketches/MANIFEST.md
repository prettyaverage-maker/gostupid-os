# Sketch Manifest

## Design Direction
GoStupid's locked look (black, white, Outfit with a typewriter face for labels, one red dot for "waiting",
no dividing lines, everything by the thumb) taking on the central idea of the original Blloc phone's
home: things come to you in one place and you answer from there, instead of going into apps. The say-it
line by the camera hole stays the way in. The question is how far the home screen moves towards a stream.

## Reference Points
- The original Blloc phone's home (user's screenshots, 2026-12-08): a command line at the top, one stream of
  messages, ride updates and headlines, a row of chips above an always-present keyboard, and a people-first
  inbox with a mark for the service each message came through.
- GoStupid 0.36.0: say-it line, what-needs-you card, tool words packed at the bottom, tools open in place.
- Carried over from earlier decisions: lists stack up from the thumb; a text is drafted, never sent for you.

## Sketches

| # | Name | Design Question | Winner | Tags |
|---|------|----------------|--------|------|
| 001 | stream-home | How much of the stream idea should the home screen take on? | **B: Type first** | home, stream, chips, inbox |
| 002 | chip-row | What goes in the chips above the keyboard, and when? | **B: The moment leads** | chips, keyboard, context |
| 003 | conversation-in-place | How is a conversation across apps read and answered from the stream? | **B: Takes the screen** | inbox, messages, reply |
| 004 | paper-and-dots | What do the map in dots, the Tidewatch look and the nine Bencho blocks look like on GoStupid's own screens? | on the canvas, with the user | canvas, map, look |
| 005 | dot-map-style | Can the live map be drawn in dots by its own style, on any phone? | **Yes**, resting on whole zoom levels | map, dots, style |

## Outcome (2026-12-08)
Sketch 001-B (type first) was built as 0.37.0 and then withdrawn: on seeing it in the app the user
preferred the previous home screen. The sketches are kept as a record of the direction that was tried.
A static mock-up and the real thing read differently here; the word list is the home screen.

## 004 (2026-12-14)
Not variants this time: ten screens on a design canvas, https://claude.ai/artifact/26U3J1WEUcNYMHy6DjeTYv,
to go through one at a time (phase 16). `004-paper-and-dots/dotmap.mjs` draws a map as dots from vector
tiles; `harbour.svg` is its picture of Sydney Harbour (map data (c) OpenStreetMap contributors).

## 005 (2026-12-14)
The live map in dots, done in the map's own style: pattern images for land and green, the coast and
roads as round-dot lines. Rendered in a browser and with MapLibre Native's own core at a phone's
density; both agree. Between whole zoom levels the dots swell and the dotted lines turn to dashes, so
the map should rest on whole levels. `005-dot-map-style/README.md` has the rules and the pictures.

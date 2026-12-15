# 005 — the dot map as a map style (2026-12-14)

The question: can GoStupidOS draw its real, live map in dots, the way board 02 shows, without a
special effect that only some phones have?

**Yes.** The map's own style can do it. Proven two ways: in a browser with MapLibre GL JS, and with
MapLibre Native's own core (the engine inside the Android app) at a phone's pixel density.

| File | What it is |
|------|------------|
| `dots-style.json` | The finished style: same tiles and fonts as `app/src/main/assets/map/gostupid-dark.json`, redrawn |
| `dots-style.images.json` | The two pattern images the style needs, as dots in an 8 x 8 cell |
| `variant.mjs` | The function that turns the app's style into the dot style; change numbers here |
| `emit.mjs` | Writes `dots-style.json` from `variant.mjs` |
| `shoot.mjs` | Renders views in headless Chromium (needs `npm i maplibre-gl@4.7.1`) |
| `render.cjs`, `raw2png.py` | Renders with the engine's own core (needs `npm i @maplibre/maplibre-gl-native@6`, `apt-get install libopengl0`, run under `xvfb-run -a`) |
| `engine-*.png` | From the engine's core at 3 pixels per dp: harbour at zoom 12, streets at zoom 16, and zoom 13.5 |
| `browser-country-z3.png` | From the browser: Australia at zoom 3 |

## How it is drawn

- **Ground** black. **Land** is a second background layer with a pattern image: one dot per 8dp cell.
- **Green** (park, wood, grass) is a fill pattern on the same 8dp cell with a second dot, so it reads
  denser and its dots line up with the land's. Its image has a black ground, so it replaces the land dots.
- **Coast**: the outline of the water as a line of round dots (dash `[0, 2.1]`, round caps). It is pushed
  1.3dp out onto the land and drawn before the water. Where two pieces of water meet, the push lands
  inside the other piece and the black water covers it, so no line crosses open water.
- **Water** is black, drawn over everything before it. Rivers are black lines.
- **Roads** are runs of dots that grow with zoom; a black line under each keeps land dots off them.
  Motorways and bridges are thin solid lines. Rail above ground is fine dashes. Buildings are gone.
- **Labels** keep their fonts, with a black halo.

The pattern images must be given to the map before it draws (`style.addImage` when the style loads),
at the screen's density. A background pattern does not ask for a missing image.

## The one thing to handle: between whole zoom levels

MapLibre stretches patterns and dashes between whole zoom levels. At 13.5 the dots are bigger and
softer and the dotted lines become short dashes (`engine-between-z13.5.png`). At whole levels
everything is crisp. So the map should come to rest on whole zoom levels: when a pinch ends, ease to
the nearest one; when fitting a route, use the whole level below the fit. While the fingers are down
the dots swell; on release they settle.

A side effect worth keeping: near Sydney's latitude whole levels are close to round scales (zoom 11
is about 1 : 200 000, 12 about 1 : 100 000, 14 about 1 : 25 000). Metres per dp is
`40075016.686 * cos(latitude) / (512 * 2^zoom)`; the scale is that times 6299.2 (dp per metre at 160 per inch).

## Not for the launcher's Google map

Google's map takes colours and line weights only. No patterns, so no dots.

Map data © OpenStreetMap contributors, tiles from OpenFreeMap.

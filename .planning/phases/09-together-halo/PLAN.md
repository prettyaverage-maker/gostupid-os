# Phase 9: Together + Halo home (prototype)

**Goal:** Replace the OS-style home with "Together": one say-it line, the one thing that needs you, and five words that open in place. The camera hole animates (the halo) when you act.

**Branch:** `prototype/together` (from `prototype/edge-scrubber`, which it supersedes).
**Switch:** Settings → Layout → Home layout → Together (prototype). Classic stays the default.
**Design references:** `concepts.html` (say it, words, now, together), `variations.html` (lit, low ink, inverted, halo). Halo was chosen, with animations instead of a counting ring.

## Built
- `together/TogetherModel.kt`: words, say-it matching (words, other screens, "call/text <name>"), what-needs-you ordering (missed call in 24h → unread texts → note → home), clues, layout switch.
- `together/TogetherHome.kt`: say-it line aligned to the camera hole, Now pager, suggestions while typing, five words that grow in place (Phone, Messages, Notes, Maps stages on real data; Camera full screen).
- `together/Halo.kt`: overlay centred on the real display cutout. Breathes on home while something needs you; animations for incoming text, typing, open, close, calling, sent, shutter, swiping cards, keypad.
- Hooks: placeCall → Call, SMS send → Sent, SMS received → Incoming, camera shutter → Shutter.
- Back and the home gesture collapse an open word first.

## Next (after using it)
- Collect what feels off on the phone; tune sizes, timings, halo intensity.
- Decide: merge as default, keep as option, or iterate.

#!/usr/bin/env python3
"""
Draws GoStupidOS's boot animation and packs it as os/vendor_extra/bootanimation/bootanimation.zip.

    python3 os/scripts/make-bootanimation.py

Black, one white ring and the name, like the rest of the phone:
  part0  plays once   the ring draws itself, then "gostupid" fades in under it
  part1  loops        the ring breathes while Android finishes starting
  part2  plays once   the name fades and the ring closes to a point

The zip must be stored, not compressed, or Android won't play it. Needs Pillow.
A new animation only shows after the OS is rebuilt and flashed (see os/README.md).
"""
import io, math, os, zipfile
from PIL import Image, ImageDraw, ImageFont

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
FONT = os.path.join(os.path.dirname(ROOT), "app/src/main/res/font/outfit_400.ttf")
OUT = os.path.join(ROOT, "vendor_extra/bootanimation/bootanimation.zip")

W, H, FPS = 1080, 600, 30
S = 3                                   # draw at 3x and shrink, for clean edges
CX, CY, R, STROKE = W // 2, 230, 56, 5
WORD, WORD_Y, WORD_SIZE = "gostupid", 372, 50


def ease(t):                            # quick to start, soft to land
    return 1 - (1 - t) ** 3


def frame(sweep=360.0, ring=1.0, word=0.0, scale=1.0):
    """One frame: the ring drawn through `sweep` degrees at brightness `ring`, the name at `word`."""
    img = Image.new("L", (W * S, H * S), 0)
    d = ImageDraw.Draw(img)
    r = R * scale * S
    if r > 1 and sweep > 0 and ring > 0:
        box = [CX * S - r, CY * S - r, CX * S + r, CY * S + r]
        d.arc(box, -90, -90 + sweep, fill=int(255 * ring), width=max(1, int(STROKE * S * max(scale, .35))))
        if sweep < 360:                 # round the two ends of the stroke
            for a in (-90, -90 + sweep):
                x = CX * S + r * math.cos(math.radians(a)) - (STROKE * S / 2) * math.cos(math.radians(a))
                y = CY * S + r * math.sin(math.radians(a)) - (STROKE * S / 2) * math.sin(math.radians(a))
                e = STROKE * S / 2
                d.ellipse([x - e, y - e, x + e, y + e], fill=int(255 * ring))
    if word > 0:
        font = ImageFont.truetype(FONT, WORD_SIZE * S)
        # a little air between the letters, set one at a time
        gap = 3 * S
        widths = [d.textlength(ch, font=font) for ch in WORD]
        x = CX * S - (sum(widths) + gap * (len(WORD) - 1)) / 2
        for ch, w in zip(WORD, widths):
            d.text((x, WORD_Y * S), ch, font=font, fill=int(255 * word), anchor="ls")
            x += w + gap
    return img.resize((W, H), Image.LANCZOS).convert("RGB")


def parts():
    draw = [frame(sweep=360 * ease((i + 1) / 26), word=0) for i in range(26)]
    name = [frame(word=ease((i + 1) / 16)) for i in range(16)]
    breathe = [frame(ring=.55 + .45 * (0.5 + 0.5 * math.cos(2 * math.pi * i / 60)), word=1) for i in range(60)]
    close = [frame(ring=1, word=max(0.0, 1 - (i + 1) / 6), scale=1 - ease((i + 1) / 12)) for i in range(12)] + [frame(sweep=0)]
    return [("part0", draw + name), ("part1", breathe), ("part2", close)]


def main():
    made = parts()
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    with zipfile.ZipFile(OUT, "w", zipfile.ZIP_STORED) as z:
        z.writestr("desc.txt", f"{W} {H} {FPS}\nc 1 0 part0\nc 0 0 part1\nc 1 0 part2\n")
        for name, frames in made:
            for i, f in enumerate(frames):
                buf = io.BytesIO()
                f.save(buf, "PNG", optimize=True)
                z.writestr(f"{name}/{i:03d}.png", buf.getvalue())
    print(f"Wrote {OUT}: " + ", ".join(f"{n} {len(f)} frames" for n, f in made))
    return made


if __name__ == "__main__":
    main()

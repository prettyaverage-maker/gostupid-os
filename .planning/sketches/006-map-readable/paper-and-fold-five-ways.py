# Five papers, five folds, each closing to a cover that gives the next turn.
IMG = '__IMG__'
W, H, TOP, HALF = 390, 784, 60, 392
def svg(body, w, h): return "url(\"data:image/svg+xml;utf8,<svg xmlns='http://www.w3.org/2000/svg' width='%d' height='%d'>%s</svg>\")" % (w, h, body)
def noise(freq, alpha, w=180, octaves=3, seed=1, bias=0):
    return svg("<filter id='n'><feTurbulence type='fractalNoise' baseFrequency='%s' numOctaves='%d' seed='%d' stitchTiles='stitch'/><feColorMatrix values='0 0 0 0 1 0 0 0 0 1 0 0 0 0 1 0 0 0 %s %s'/></filter><rect width='100%%25' height='100%%25' filter='url(%%23n)'/>" % (freq, octaves, seed, alpha, bias), w, w)
GRAIN = noise('.85', '.13')
STAIN = noise('.011', '.14', 420, 3, 7, '-.05')
# name, what, paper background, veil over the printed map (background + blend)
TEX = {
 1: ('Dot matrix', 'Everything is printed in dots, the map and the cover. The doors snap shut, then it folds in half.',
     'background-color:#101010;background-image:radial-gradient(circle,rgba(244,244,244,.16) .8px,rgba(244,244,244,0) 1.2px);background-size:4px 4px',
     'background-image:radial-gradient(circle,rgba(0,0,0,0) 1.05px,rgba(0,0,0,.82) 1.6px);background-size:4px 4px'),
 2: ('Old chart', 'Worn, blotchy paper. It folds in half first, then two doors close and the cover splits down the middle.',
     f'background-color:#1c1b19;background-image:{GRAIN},{STAIN},linear-gradient(120deg,rgba(255,255,255,.05),rgba(255,255,255,0) 40%,rgba(0,0,0,.22))',
     f'background-image:{GRAIN},{STAIN};mix-blend-mode:screen;opacity:.85'),
 3: ('Graph paper', 'Fine ruled squares. It folds in thirds like a letter, to a wide cover.',
     'background-color:#141414;background-image:linear-gradient(rgba(244,244,244,.13) 1px,rgba(0,0,0,0) 1px),linear-gradient(90deg,rgba(244,244,244,.13) 1px,rgba(0,0,0,0) 1px),linear-gradient(rgba(244,244,244,.05) 1px,rgba(0,0,0,0) 1px),linear-gradient(90deg,rgba(244,244,244,.05) 1px,rgba(0,0,0,0) 1px);background-size:65px 65px,65px 65px,13px 13px,13px 13px',
     'background-image:linear-gradient(rgba(244,244,244,.1) 1px,rgba(0,0,0,0) 1px),linear-gradient(90deg,rgba(244,244,244,.1) 1px,rgba(0,0,0,0) 1px);background-size:65px 65px'),
 4: ('Newsprint', 'Coarse halftone, like a newspaper. Three columns fold over each other, then it folds in half.',
     f'background-color:#171717;background-image:radial-gradient(circle,rgba(244,244,244,.13) 1.3px,rgba(244,244,244,0) 1.9px),radial-gradient(circle,rgba(244,244,244,.13) 1.3px,rgba(244,244,244,0) 1.9px),{GRAIN};background-size:7px 7px,7px 7px,180px 180px;background-position:0 0,3.5px 3.5px,0 0',
     'background-image:radial-gradient(circle,rgba(0,0,0,0) 1.9px,rgba(0,0,0,.7) 2.7px),radial-gradient(circle,rgba(0,0,0,0) 1.9px,rgba(0,0,0,.7) 2.7px);background-size:7px 7px;background-position:0 0,3.5px 3.5px;opacity:.75'),
 5: ('Linen', 'Cloth-backed, like a survey map. One slow page turn, then it folds in half.',
     'background-color:#191919;background-image:repeating-linear-gradient(0deg,rgba(244,244,244,.07) 0 1px,rgba(0,0,0,0) 1px 3px),repeating-linear-gradient(90deg,rgba(244,244,244,.07) 0 1px,rgba(0,0,0,0) 1px 3px)',
     'background-image:repeating-linear-gradient(0deg,rgba(0,0,0,.4) 0 1px,rgba(0,0,0,0) 1px 3px),repeating-linear-gradient(90deg,rgba(0,0,0,.4) 0 1px,rgba(0,0,0,0) 1px 3px)'),
}
base = f'''
.fo{{display:none;position:absolute;left:0;top:{TOP}px;width:{W}px;height:{H}px}}
.fo.on{{display:block}}
.fo .sheet{{position:absolute;left:0;top:0;width:{W}px;height:{H}px;perspective:1500px;perspective-origin:50% 40%;transform:translate(0,6px) scale(.94);filter:drop-shadow(0 14px 18px rgba(0,0,0,.75))}}
.fo .h{{position:absolute;transform-style:preserve-3d}}
.fo .f{{position:absolute;left:0;top:0;width:100%;height:100%;overflow:hidden;backface-visibility:hidden;-webkit-backface-visibility:hidden;background:#0c0c0c}}
.fo .f img{{position:absolute;width:390px;height:844px}}
.fo .f::after{{content:"";position:absolute;inset:0;pointer-events:none}}
.fo .f::before{{content:"";position:absolute;inset:0;z-index:1;pointer-events:none;box-shadow:inset 0 0 20px rgba(0,0,0,.55),inset 0 0 0 .5px rgba(255,255,255,.15)}}
.fo .cv{{position:absolute;left:0;top:0;width:100%;height:100%;overflow:hidden;backface-visibility:hidden;-webkit-backface-visibility:hidden;box-shadow:inset 0 0 0 .5px rgba(244,244,244,.12),inset 0 0 24px rgba(0,0,0,.5)}}
.fo .cx{{transform:rotateX(180deg)}}
.fo .cy{{transform:rotateY(180deg)}}
.fo .ci{{position:absolute;top:0;box-sizing:border-box;height:100%;padding:18px 16px 16px;color:#f4f4f4;display:flex;flex-direction:column}}
.fo .mono{{font:400 9px/14px 'JetBrains Mono',monospace;letter-spacing:.14em;color:#8c8c8c}}
.fo .big{{font:500 44px/46px Outfit,sans-serif;letter-spacing:-.03em}}
.fo .st{{margin-top:4px;font:400 17px/22px Outfit,sans-serif}}
.v1 .big,.v1 .st{{font-family:'JetBrains Mono',monospace;letter-spacing:-.02em}}.v1 .big{{font-size:38px}}.v1 .st{{font-size:14px;line-height:20px}}
@media (prefers-reduced-motion:reduce){{.fo .h,.fo .sheet{{transition:none!important}}}}
'''
for n, (_, _, paper, veil) in TEX.items():
    base += f'.v{n} .p,.v{n} .cv{{{paper}}}\n.v{n} .f::after{{{veil}}}\n'
def face(x, y): return f'<div class="f"><img src="{IMG}" alt="" style="left: {-x}px; top: {-TOP-y}px"></div>'
ARROW = '<path d="M52 66V34a10 10 0 0 0-10-10H16"></path><path d="M28 10L14 24l14 14"></path>'
def arrow(size, dotted=False):
    dash = ' stroke-dasharray="0.1 8.5"' if dotted else ''
    return f'<svg width="{size}" height="{size}" viewBox="0 0 74 74" fill="none" stroke="#f4f4f4" stroke-width="{6 if dotted else 5}" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"{dash}>{ARROW}</svg>'
FOOT = '<div style="height:1px;background:rgba(244,244,244,.14);margin-bottom:10px"></div><div class="mono" style="display:grid;grid-template-columns:48px 1fr;row-gap:4px"><span>THEN</span><span style="color:#f4f4f4">RIGHT · SPIT ROAD</span><span>ARRIVE</span><span style="color:#f4f4f4">22:28 · 6.2 KM</span></div>'
def tall(w, dotted=False, small=False):
    a = arrow(56 if small else 74, dotted)
    return (f'<div class="ci" style="left:0;width:{w}px"><div class="mono" style="display:flex;justify-content:space-between"><span>DRIVING</span><span>14 MIN</span></div>'
            f'<div style="margin:{22 if small else 34}px 0 14px -4px">{a}</div><div class="big"{" style=font-size:34px" if small else ""}>300 m</div><div class="st">Left onto Military Road</div><div style="flex:1"></div>{FOOT}</div>')
def wide(w):
    return (f'<div class="ci" style="left:0;width:{w}px"><div class="mono" style="display:flex;justify-content:space-between"><span>DRIVING</span><span>14 MIN</span></div>'
            f'<div style="display:flex;align-items:center;gap:18px;margin-top:26px">{arrow(84)}<div><div class="big" style="font-size:54px;line-height:56px">300 m</div><div class="st" style="font-size:19px">Left onto Military Road</div></div></div><div style="flex:1"></div>{FOOT}</div>')
def cover(inner, flip, shift=0):
    inner = inner.replace('style="left:0;', f'style="left:{-shift}px;')
    return f'<div class="cv {flip}">{inner}</div>'
E, SET = 'cubic-bezier(.5,0,.2,1)', 'cubic-bezier(.3,1.35,.5,1)'
def hinge(v, sel, box, origin, shut, rest='none', dur=1.0, d_open=0, d_shut=0, ease_open=SET):
    l, t, w, h = box
    return (f'.v{v} {sel}{{left:{l}px;top:{t}px;width:{w}px;height:{h}px;transform-origin:{origin};transform:{rest};transition:transform {dur}s {ease_open} {d_open}s}}\n'
            f'.v{v}.shut {sel}{{transform:{shut};transition:transform {dur}s {E} {d_shut}s}}\n')
def box(v, sel, b):
    l, t, w, h = b
    return f'.v{v} {sel}{{left:{l}px;top:{t}px;width:{w}px;height:{h}px}}\n'
def settle(v, cx, cy, scale, d_shut, land_y=360):
    return (f'.v{v} .sheet{{transform-origin:{cx}px {cy}px;transition:transform 1s cubic-bezier(.3,0,.1,1) 0s}}\n'
            f'.v{v}.shut .sheet{{transform:translate({195-cx}px,{land_y-cy}px) scale({scale});transition-delay:{d_shut}s}}\n')
out = {}
Q = 97.5
# 1 Dot matrix: gate, quick. Doors, then the bottom half up. Cover: back of the bottom middle.
css = ''
for r, top in (('t', 0), ('b', HALF)):
    css += hinge(1, f'.g{r}', (0, top, W, HALF), '50% 0', 'rotateX(179.6deg)' if r == 'b' else 'none', 'rotateX(-4deg)' if r == 'b' else 'none', .8, 0, .95)
    css += box(1, f'.g{r} .c', (Q, 0, 195, HALF))
    css += hinge(1, f'.g{r} .l', (0, 0, Q, HALF), '100% 50%', 'rotateY(179.5deg)', 'rotateY(8deg)', .75, .7, 0)
    css += hinge(1, f'.g{r} .r', (292.5, 0, Q, HALF), '0 50%', 'rotateY(-179.5deg)', 'rotateY(-8deg)', .75, .9, .2)
css += settle(1, 195, 196, 1.06, 1.7)
def g1(r, top, cv=''):
    return f'<div class="h g{r}"><div class="h p c">{face(Q,top)}{cv}</div><div class="h p l">{face(0,top)}</div><div class="h p r">{face(292.5,top)}</div></div>'
out[1] = (css, g1('t', 0) + g1('b', HALF, cover(tall(195, dotted=True), 'cx')))
# 2 Old chart: in half first, then the doors. The cover is the backs of the two doors.
css = ''
for c, x, w in (('l', 0, Q), ('c', Q, 195), ('r', 292.5, Q)):
    if c == 'l': css += hinge(2, '.dl', (x, 0, w, HALF), '100% 50%', 'rotateY(179.5deg)', 'rotateY(7deg)', 1.1, 0, 1.0)
    if c == 'r': css += hinge(2, '.dr', (x, 0, w, HALF), '0 50%', 'rotateY(-179.5deg)', 'rotateY(-7deg)', 1.1, .3, 1.35)
    if c == 'c': css += box(2, '.dc', (x, 0, w, HALF))
    css += box(2, f'.d{c} .tp', (0, 0, w, HALF))
    css += hinge(2, f'.d{c} .bt', (0, HALF, w, HALF), '50% 0', 'rotateX(179.6deg)', 'rotateX(-4deg)', 1.1, 1.3, 0)
css += settle(2, 195, 196, 1.06, 2.45)
def d2(c, x, w, cv=''):
    return f'<div class="h d{c}"><div class="h p tp">{face(x,0)}{cv}</div><div class="h p bt">{face(x,HALF)}</div></div>'
out[2] = (css, d2('c', Q, 195) + d2('l', 0, Q, cover(tall(195), 'cy', 0)) + d2('r', 292.5, Q, cover(tall(195), 'cy', Q)))
# 3 Graph paper: thirds. Bottom up, top down. Cover: back of the top third, wide.
T = 261
css = box(3, '.m', (0, T, W, T)) + hinge(3, '.lo', (0, 2*T, W, H-2*T), '50% 0', 'rotateX(179.6deg)', 'rotateX(-5deg)', 1.2, 1.0, 0) + hinge(3, '.up', (0, 0, W, T), '50% 100%', 'rotateX(-178.8deg)', 'rotateX(5deg)', 1.2, 0, .9) + settle(3, 195, 391.5, .9, 2.0)
out[3] = (css, f'<div class="h p m">{face(0,T)}</div><div class="h p lo">{face(0,2*T)}</div><div class="h p up">{face(0,0)}{cover(wide(390), "cx")}</div>')
# 4 Newsprint: three columns, left over the middle then right over that; then the bottom half up. Cover: back of the bottom middle.
C = 130
css = ''
for r, top in (('t', 0), ('b', HALF)):
    css += hinge(4, f'.k{r}', (0, top, W, HALF), '50% 0', 'rotateX(179.6deg)' if r == 'b' else 'none', 'rotateX(-4deg)' if r == 'b' else 'none', 1.0, 0, 1.5)
    css += box(4, f'.k{r} .c', (C, 0, C, HALF))
    css += hinge(4, f'.k{r} .l', (0, 0, C, HALF), '100% 50%', 'rotateY(179.6deg)', 'rotateY(6deg)', 1.0, 1.25, 0)
    css += hinge(4, f'.k{r} .r', (2*C, 0, C, HALF), '0 50%', 'rotateY(-178.9deg)', 'rotateY(-6deg)', 1.0, .85, .55)
css += settle(4, 195, 196, 1.4, 2.5)
def k4(r, top, cv=''):
    return f'<div class="h k{r}"><div class="h p c">{face(C,top)}{cv}</div><div class="h p l">{face(0,top)}</div><div class="h p r">{face(2*C,top)}</div></div>'
out[4] = (css, k4('t', 0) + k4('b', HALF, cover(tall(130, small=True), 'cx')))
# 5 Linen: one slow page turn (right over left), then the bottom half up. Cover: back of the bottom left.
css = ''
for r, top in (('t', 0), ('b', HALF)):
    css += hinge(5, f'.b{r}', (0, top, W, HALF), '50% 0', 'rotateX(179.6deg)' if r == 'b' else 'none', 'rotateX(-4deg)' if r == 'b' else 'none', 1.2, 0, 1.5)
    css += box(5, f'.b{r} .l', (0, 0, 195, HALF))
    css += hinge(5, f'.b{r} .r', (195, 0, 195, HALF), '0 50%', 'rotateY(-179.5deg)', 'rotateY(-6deg)', 1.6, 1.0, 0)
css += settle(5, 97.5, 196, 1.06, 2.7)
def b5(r, top, cv=''):
    return f'<div class="h b{r}"><div class="h p l">{face(0,top)}{cv}</div><div class="h p r">{face(195,top)}</div></div>'
out[5] = (css, b5('t', 0) + b5('b', HALF, cover(tall(195), 'cx')))
def all_css(): return base + ''.join(out[i][0] for i in out)
def all_html(cls): return ''.join(f'<div class="fo v{i} {cls(i)}"><div class="sheet">{out[i][1]}</div></div>\n' for i in out)

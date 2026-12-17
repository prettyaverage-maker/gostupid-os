# Five ways to fold the map. Each: css + markup under .fv.vN ; add class "shut" to fold, "on" to show.
import sys
sys.path.insert(0, '/tmp/claude-0/-home-user-gostupid-os/aed9396e-2025-5276-97ad-01c7be303aa1/scratchpad/fold2')
import gen as packet
IMG = '__IMG__'
E = 'cubic-bezier(.45,0,.15,1)'
W, H, TOP = 390, 784, 60
base = f'''
.fv{{display:none;position:absolute;left:0;top:{TOP}px;width:{W}px;height:{H}px}}
.fv.on{{display:block}}
.fv .sheet{{position:absolute;left:0;top:0;width:{W}px;height:{H}px;perspective:1700px;perspective-origin:50% 45%}}
.fv .h{{position:absolute;transform-style:preserve-3d;background-color:#171717;background-image:linear-gradient(115deg,rgba(255,255,255,.05),rgba(255,255,255,0) 45%,rgba(0,0,0,.18))}}
.fv .h.bare{{background:none}}
.fv .f{{position:absolute;left:0;top:0;width:100%;height:100%;overflow:hidden;backface-visibility:hidden;-webkit-backface-visibility:hidden;background:#0c0c0c;box-shadow:inset 0 0 0 .5px rgba(244,244,244,.07)}}
.fv .f img{{position:absolute;width:390px;height:844px}}
.fv .cv{{position:absolute;left:0;top:0;width:100%;height:100%;box-sizing:border-box;padding:18px 16px;backface-visibility:hidden;-webkit-backface-visibility:hidden;background-color:#171717;background-image:linear-gradient(115deg,rgba(255,255,255,.05),rgba(255,255,255,0) 45%,rgba(0,0,0,.18));color:#f4f4f4;display:flex;flex-direction:column;justify-content:flex-end}}
.fv .cv b{{font:500 22px/26px Outfit,sans-serif;letter-spacing:-.02em}}
.fv .cv i{{font:400 12px/16px Outfit,sans-serif;font-style:normal;color:#8c8c8c}}
.fv .cx{{transform:rotateX(180deg)}}
@media (prefers-reduced-motion:reduce){{.fv .h,.fv .sheet{{transition:none!important}}}}
'''
def face(x, y): return f'<div class="f"><img src="{IMG}" alt="" style="left: {-x}px; top: {-TOP-y}px"></div>'
COVER = '<div class="cv cx"><b>Sydney</b><i>Map · 1 : 100 000</i></div>'
def rule(v, sel, box, origin, shut, dur, d_open, d_shut):
    l, t, w, h = box
    return (f'.v{v} {sel}{{left:{l}px;top:{t}px;width:{w}px;height:{h}px;transform-origin:{origin};transition:transform {dur}s {E} {d_open}s}}\n'
            f'.v{v}.shut {sel}{{transform:{shut};transition-delay:{d_shut}s}}\n')
def sheet_rule(v, cx, cy, scale, d_open, d_shut):
    # packet centre (cx,cy) in sheet space goes to the middle of the screen
    return (f'.v{v} .sheet{{transform-origin:{cx}px {cy}px;transition:transform .8s cubic-bezier(.3,0,.1,1) {d_open}s}}\n'
            f'.v{v}.shut .sheet{{transform:translate({195-cx}px,{360-cy}px) scale({scale});transition-delay:{d_shut}s}}\n')

out = {}
# 1 Packet: the one already on the Maps board (cover, printed backs).
out[1] = ('', None)

# 2 Concertina: four strips, zigzag upward.
S = 196
css = ''.join([
  rule(2, '.a0', (0, 0, W, S), '50% 0', 'none', .8, 0, 0),
  rule(2, '.a1', (0, S, W, S), '50% 0', 'rotateX(-179.4deg)', .8, .5, 1.0),
  rule(2, '.a2', (0, S, W, S), '50% 0', 'rotateX(179.4deg)', .8, 1.0, .5),
  rule(2, '.a3', (0, S, W, S), '50% 0', 'rotateX(-179.4deg)', .8, 1.5, 0),
  sheet_rule(2, 195, 98, .78, 0, 1.7)])
html = f'<div class="h a0">{face(0,0)}<div class="h a1">{face(0,S)}<div class="h a2">{face(0,2*S)}<div class="h a3">{face(0,3*S)}</div></div></div></div>'
out[2] = (css, html)

# 3 Gate: two doors close over the middle, then the bottom half folds up.
Q, HALF = 97.5, 392
css = ''
for r, top in (('t', 0), ('b', HALF)):
    css += rule(3, f'.g{r}', (0, top, W, HALF), '50% 0', 'rotateX(179.6deg)' if r == 'b' else 'none', .9, 0, 1.2)
    css += rule(3, f'.g{r} .c', (Q, 0, 195, HALF), '50% 50%', 'none', .9, 0, 0)
    css += rule(3, f'.g{r} .l', (0, 0, Q, HALF), '100% 50%', 'rotateY(179.5deg)', .9, .8, 0)
    css += rule(3, f'.g{r} .r', (292.5, 0, Q, HALF), '0 50%', 'rotateY(-179.5deg)', .9, 1.1, .3)
css += sheet_rule(3, 195, 196, .82, 0, 2.0)
def gate(r, top, cover=''):
    return f'<div class="h bare g{r}"><div class="h c">{face(Q,top)}{cover}</div><div class="h l">{face(0,top)}</div><div class="h r">{face(292.5,top)}</div></div>'
out[3] = (css, gate('t', 0) + gate('b', HALF, COVER))

# 4 Letter: thirds. The bottom comes up, the top comes down.
T = 261
css = ''.join([
  rule(4, '.m', (0, T, W, T), '50% 50%', 'none', 1, 0, 0),
  rule(4, '.lo', (0, 2*T, W, H-2*T), '50% 0', 'rotateX(179.6deg)', 1.0, .9, 0),
  rule(4, '.up', (0, 0, W, T), '50% 100%', 'rotateX(-178.8deg)', 1.0, 0, .8),
  sheet_rule(4, 195, 391.5, .66, 0, 1.6)])
out[4] = (css, f'<div class="h m">{face(0,T)}</div><div class="h lo">{face(0,2*T)}</div><div class="h up">{face(0,0)}{COVER}</div>')

# 5 Road map: three columns concertina sideways, then in half.
C = 130
css = ''
for r, top in (('t', 0), ('b', HALF)):
    css += rule(5, f'.k{r}', (0, top, W, HALF), '50% 0', 'rotateX(-179.6deg)' if r == 'b' else 'none', .9, 0, 1.4)
    css += rule(5, f'.k{r} .s0', (0, 0, C, HALF), '0 50%', 'none', .9, 0, 0)
    css += rule(5, f'.k{r} .s1', (C, 0, C, HALF), '0 50%', 'rotateY(179.4deg)', .9, .8, .5)
    css += rule(5, f'.k{r} .s2', (C, 0, C, HALF), '0 50%', 'rotateY(-179.4deg)', .9, 1.3, 0)
css += sheet_rule(5, 65, 196, 1.2, 0, 2.2)
def col(r, top, cover=''):
    return f'<div class="h bare k{r}"><div class="h s0">{face(0,top)}{cover}<div class="h s1">{face(C,top)}<div class="h s2">{face(2*C,top)}</div></div></div></div>'
out[5] = (css, col('b', HALF) + col('t', 0))

NAMES = {1: 'Packet', 2: 'Concertina', 3: 'Gate', 4: 'Letter', 5: 'Road map'}
WHAT = {1: 'Cover, printed backs, opens in three moves. The one from your video.',
        2: 'Four strips zigzag up into one.',
        3: 'Two doors close over the middle, then it folds in half.',
        4: 'Folds in thirds like a letter: bottom up, top down.',
        5: 'Three columns concertina sideways, then in half. A glovebox road map.'}
def all_css():
    p = packet.css.replace('.paper', '.v1 .paper').replace('.v1 .paper.shut', '.v1.shut .paper')
    for s in ('.row', '.r1', '.r2', '.r3', '.pan', '.pl', '.pr', '.face', '.back', '.by', '.bx', '.dim'):
        pass
    p = p.replace('.paper', '.v1 .paper', 0)
    p += '.v1 .paper{top:0}\n'
    return base + p + ''.join(out[i][0] for i in (2, 3, 4, 5))
def all_html(cls):
    h = f'<div class="fv v1 {cls(1)}">' + packet.html.replace('<div class="paper {SHUT}">', '<div class="paper">').replace('__IMG__', IMG) + '</div>\n'
    for i in (2, 3, 4, 5):
        h += f'<div class="fv v{i} {cls(i)}"><div class="sheet">{out[i][1]}</div></div>\n'
    return h

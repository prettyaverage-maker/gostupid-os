# The gate fold, as paper: grain, creases, shade that follows each turn, and a cover that still gives directions.
IMG = '__IMG__'
E = 'cubic-bezier(.5,0,.2,1)'
SETTLE = 'cubic-bezier(.3,1.35,.5,1)'
Q, HALF, W, H, TOP = 97.5, 392, 390, 784, 60
GRAIN = "url(\"data:image/svg+xml;utf8,<svg xmlns='http://www.w3.org/2000/svg' width='180' height='180'><filter id='n'><feTurbulence type='fractalNoise' baseFrequency='.85' numOctaves='3' stitchTiles='stitch'/><feColorMatrix values='0 0 0 0 1 0 0 0 0 1 0 0 0 0 1 0 0 0 .13 0'/></filter><rect width='100%25' height='100%25' filter='url(%23n)'/></svg>\")"
FIBRE = "url(\"data:image/svg+xml;utf8,<svg xmlns='http://www.w3.org/2000/svg' width='240' height='240'><filter id='f'><feTurbulence type='fractalNoise' baseFrequency='.012 .5' numOctaves='2' stitchTiles='stitch'/><feColorMatrix values='0 0 0 0 1 0 0 0 0 1 0 0 0 0 1 0 0 0 .07 0'/></filter><rect width='100%25' height='100%25' filter='url(%23f)'/></svg>\")"
STAIN = "url(\"data:image/svg+xml;utf8,<svg xmlns='http://www.w3.org/2000/svg' width='420' height='420'><filter id='s'><feTurbulence type='fractalNoise' baseFrequency='.011' numOctaves='3' seed='7' stitchTiles='stitch'/><feColorMatrix values='0 0 0 0 1 0 0 0 0 1 0 0 0 0 1 0 0 0 .9 -.34'/></filter><rect width='100%25' height='100%25' filter='url(%23s)' opacity='.16'/></svg>\")"
PAPER = f"background-color:#1c1b19;background-image:{GRAIN},{FIBRE},{STAIN},linear-gradient(120deg,rgba(255,255,255,.05),rgba(255,255,255,0) 40%,rgba(0,0,0,.22))"
css = f'''
.gate{{position:absolute;left:0;top:{TOP}px;width:{W}px;height:{H}px}}
.gate .sheet{{position:absolute;left:0;top:0;width:{W}px;height:{H}px;perspective:1500px;perspective-origin:50% 40%;transform-origin:195px 196px;transform:translate(0,6px) scale(.94);filter:drop-shadow(0 14px 18px rgba(0,0,0,.75));transition:transform 1s cubic-bezier(.3,0,.1,1) 0s}}
.gate.shut .sheet{{transform:translate(0,164px) scale(1.06);transition-delay:2.3s}}
.gate .h{{position:absolute;transform-style:preserve-3d}}
.gate .p{{{PAPER}}}
.gate .f{{position:absolute;left:0;top:0;width:100%;height:100%;overflow:hidden;backface-visibility:hidden;-webkit-backface-visibility:hidden;background:#0c0c0c}}
.gate .f img{{position:absolute;width:390px;height:844px}}
.gate .f::after{{content:"";position:absolute;inset:0;background-image:{GRAIN},{STAIN};mix-blend-mode:screen;opacity:.8;pointer-events:none}}
.gate .f::before{{content:"";position:absolute;inset:0;z-index:1;pointer-events:none;box-shadow:inset 0 0 22px rgba(0,0,0,.6),inset 0 0 0 .5px rgba(255,255,255,.16)}}
.gate .sh{{position:absolute;inset:0;pointer-events:none;opacity:.22;transition:opacity 1s ease}}
.gate .gt,.gate .gb{{left:0;width:{W}px;height:{HALF}px}}
.gate .gt{{top:0}}
.gate .gb{{top:{HALF}px;transform-origin:50% 0;transform:rotateX(-5deg);transition:transform 1.1s {SETTLE} 0s}}
.gate.shut .gb{{transform:rotateX(179.6deg);transition:transform 1.1s {E} 1.25s}}
.gate .c{{left:{Q}px;top:0;width:195px;height:{HALF}px}}
.gate .l{{left:0;top:0;width:{Q}px;height:{HALF}px;transform-origin:100% 50%;transform:rotateY(9deg);transition:transform 1.1s {SETTLE} .95s}}
.gate .r{{left:292.5px;top:0;width:{Q}px;height:{HALF}px;transform-origin:0 50%;transform:rotateY(-9deg);transition:transform 1.1s {SETTLE} 1.25s}}
.gate.shut .l{{transform:rotateY(179.5deg);transition:transform 1s {E} 0s}}
.gate.shut .r{{transform:rotateY(-179.5deg);transition:transform 1s {E} .3s}}
.gate .l .sh{{background:linear-gradient(90deg,rgba(0,0,0,.75),rgba(0,0,0,.15));transition-delay:.95s}}
.gate .r .sh{{background:linear-gradient(270deg,rgba(0,0,0,.75),rgba(0,0,0,.15));transition-delay:1.25s}}
.gate .gb>.sh{{background:linear-gradient(180deg,rgba(0,0,0,.2),rgba(0,0,0,.7))}}
.gate.shut .l .sh{{opacity:1;transition-delay:0s}}
.gate.shut .r .sh{{opacity:1;transition-delay:.3s}}
.gate .crease{{position:absolute;pointer-events:none;opacity:.9}}
.gate .cv{{left:{Q}px;top:0;width:195px;height:{HALF}px;position:absolute;transform:rotateX(180deg);backface-visibility:hidden;-webkit-backface-visibility:hidden;box-sizing:border-box;padding:18px 16px 16px;color:#f4f4f4;display:flex;flex-direction:column;{PAPER};box-shadow:inset 0 0 0 .5px rgba(244,244,244,.1)}}
.gate .cv::before{{content:"";position:absolute;left:0;right:0;top:50%;height:1px;background:linear-gradient(90deg,rgba(255,255,255,0),rgba(255,255,255,.06),rgba(255,255,255,0))}}
.gate .mono{{font:400 9px/14px 'JetBrains Mono',monospace;letter-spacing:.14em;color:#8c8c8c}}
.onmap{{transition:opacity .4s ease 2.2s}}
.onmap.shut{{opacity:0;pointer-events:none;transition-delay:0s}}
.cap{{opacity:0;pointer-events:none;transition:opacity .3s ease 0s}}
.cap.shut{{opacity:1;pointer-events:auto;transition-delay:3.2s}}
@media (prefers-reduced-motion:reduce){{.gate .h,.gate .sheet,.gate .sh,.onmap,.cap{{transition:none!important}}}}
'''
def face(x, y): return f'<div class="f"><img src="{IMG}" alt="" style="left: {-x}px; top: {-TOP-y}px"></div>'
COVER = '''<div class="cv">
<div class="mono" style="display:flex;justify-content:space-between"><span>DRIVING</span><span>14 MIN</span></div>
<svg width="74" height="74" viewBox="0 0 74 74" fill="none" stroke="#f4f4f4" stroke-width="5" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true" style="margin:34px 0 16px -4px"><path d="M52 66V34a10 10 0 0 0-10-10H16"></path><path d="M28 10L14 24l14 14"></path></svg>
<div style="font:500 44px/46px Outfit,sans-serif;letter-spacing:-.03em">300 m</div>
<div style="margin-top:4px;font:400 17px/22px Outfit,sans-serif;color:#f4f4f4">Left onto Military Road</div>
<div style="flex:1"></div>
<div style="height:1px;background:rgba(244,244,244,.12);margin-bottom:10px"></div>
<div class="mono" style="display:grid;grid-template-columns:48px 1fr;row-gap:4px"><span>THEN</span><span style="color:#f4f4f4">RIGHT · SPIT ROAD</span><span>ARRIVE</span><span style="color:#f4f4f4">22:28 · 6.2 KM</span></div>
</div>'''
def half(r, top, cover=''):
    return (f'<div class="h g{r}"><div class="h p c">{face(Q,top)}</div>{cover}'
            f'<div class="h p l">{face(0,top)}<div class="sh"></div></div><div class="h p r">{face(292.5,top)}<div class="sh"></div></div>'
            + ('<div class="sh"></div>' if r == 'b' else '') + '</div>')
creases = ''.join(f'<div class="crease" style="left:{x}px;top:0;width:2px;height:{H}px;background:linear-gradient(90deg,rgba(0,0,0,.5),rgba(255,255,255,.07))"></div>' for x in (96.5, 291.5)) + f'<div class="crease" style="left:0;top:391px;width:{W}px;height:2px;background:linear-gradient(180deg,rgba(0,0,0,.5),rgba(255,255,255,.07))"></div>'
def html(shut): return f'<div class="gate {shut}"><div class="sheet">{half("t",0)}{half("b",HALF,COVER)}</div></div>'

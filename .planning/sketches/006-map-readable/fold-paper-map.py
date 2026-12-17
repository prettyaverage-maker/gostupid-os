# Builds the paper-map fold: css and markup, for the test page and for the canvas board.
IMG = '__IMG__'
E = 'cubic-bezier(.45,0,.15,1)'
css = f'''
.paper{{position:absolute;left:0;top:60px;width:390px;height:784px;perspective:1700px;perspective-origin:50% 45%;transform-origin:97.5px 392px;transition:transform .7s cubic-bezier(.3,0,.1,1) 0s}}
.paper.shut{{transform:translate(97.5px,-40px) scale(1.12);transition-delay:1.55s}}
.row,.pan{{position:absolute;transform-style:preserve-3d}}
.row{{left:0;width:390px;height:261px;transition:transform .8s {E}}}
.r1{{top:0;transform-origin:50% 100%;transition-delay:.25s}}
.r2{{top:261px}}
.r3{{top:522px;height:262px;transform-origin:50% 0;transition-delay:.85s}}
.pan{{top:0;width:195px;height:100%}}
.pl{{left:0}}
.pr{{left:195px;transform-origin:0 50%;transition:transform .95s {E} 1.45s}}
.paper.shut .pr{{transform:rotateY(-179.5deg);transition-delay:0s}}
.paper.shut .r3{{transform:rotateX(179.6deg);transition-delay:.75s}}
.paper.shut .r1{{transform:rotateX(-178.8deg);transition-delay:1.3s}}
.face{{position:absolute;left:0;top:0;width:100%;height:100%;overflow:hidden;backface-visibility:hidden;-webkit-backface-visibility:hidden;background:#0c0c0c;box-shadow:inset 0 0 0 .5px rgba(244,244,244,.07)}}
.face img{{position:absolute;width:390px;height:844px}}
.back{{background-color:#171717;background-image:linear-gradient(115deg,rgba(255,255,255,.05),rgba(255,255,255,0) 45%,rgba(0,0,0,.18));box-sizing:border-box;padding:18px 16px;color:#f4f4f4}}
.by{{transform:rotateY(180deg)}}
.bx{{transform:rotateX(180deg)}}
.back h3{{margin:0 0 10px;font:500 15px/18px Outfit,sans-serif;letter-spacing:-.01em}}
.back p,.back li{{margin:0;font:400 9px/15px 'JetBrains Mono',monospace;letter-spacing:.1em;color:#8c8c8c;list-style:none}}
.back ul{{margin:0;padding:0}}
.dim{{position:absolute;left:0;top:0;width:100%;height:100%;background:#000;opacity:0;pointer-events:none;transition:opacity .8s ease;transform:translateZ(.4px)}}
.onmap{{transition:opacity .35s ease 2.3s}}
.onmap.shut{{opacity:0;pointer-events:none;transition-delay:0s}}
.cap{{opacity:0;pointer-events:none;transition:opacity .3s ease 0s}}
.cap.shut{{opacity:1;pointer-events:auto;transition-delay:2.2s}}
@media (prefers-reduced-motion:reduce){{.paper,.row,.pr,.dim,.onmap,.cap{{transition:none}}}}
'''
def front(col, row):
    return f'<div class="face"><img src="{IMG}" alt="" style="left: {-195*col}px; top: {-60-261*row}px"></div>'
key = '''<h3>Key</h3><ul><li>━━ &nbsp;MAIN ROAD</li><li>── &nbsp;STREET</li><li>╌╌ &nbsp;YOUR ROUTE</li><li>● &nbsp;&nbsp;PLACE</li><li>∴ &nbsp;&nbsp;LAND</li><li>∷ &nbsp;&nbsp;PARK</li></ul>'''
saved = '''<h3>Saved</h3><ul><li>HOME &nbsp;· 12 MIN</li><li>WORK &nbsp;· 31 MIN</li></ul>'''
know = '''<h3>This map</h3><p>DRAWN ON THIS PHONE.<br>RESTS ON WHOLE SCALES.<br>NORTH IS UP UNTIL YOU TURN IT.</p>'''
credit = '''<h3>Thanks</h3><p>MAP DATA<br>© OPENSTREETMAP<br>CONTRIBUTORS</p>'''
cover = f'''<span style="display:block;position:relative;width:112px;height:92px;margin:30px auto 20px;overflow:hidden"><img src="{IMG}" alt="" style="left:-10px;top:-40px;width:132px;height:286px"></span><h3 style="margin:0;font:500 22px/26px Outfit,sans-serif;letter-spacing:-.02em">Sydney</h3><p style="font:400 12px/16px Outfit,sans-serif;letter-spacing:0;color:#8c8c8c">Map · 1 : 100 000</p>'''
def pan(col, row, back=None, flip='by'):
    b = f'<div class="face back {flip}">{back}</div>' if back else ''
    return f'<div class="pan {"pr" if col else "pl"}">{front(col,row)}{b}</div>'
html = f'''<div class="paper {{SHUT}}">
<div class="row r2">{pan(0,1)}{pan(1,1,know)}</div>
<div class="row r3">{pan(0,2,saved,'bx')}{pan(1,2,credit)}</div>
<div class="row r1">{pan(0,0,cover,'bx')}{pan(1,0,key)}</div>
</div>'''

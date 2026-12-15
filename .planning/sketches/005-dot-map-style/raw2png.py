import sys
from PIL import Image
raw, out, w, h = sys.argv[1], sys.argv[2], int(sys.argv[3]), int(sys.argv[4])
im = Image.frombytes('RGBA', (w, h), open(raw, 'rb').read())
bg = Image.new('RGB', (w, h), (0, 0, 0))
bg.paste(im.convert('RGB'), (0, 0))
bg.save(out)
if len(sys.argv) > 5:
    x0, y0, x1, y1 = [int(v) for v in sys.argv[5].split(',')]
    bg.crop((x0, y0, x1, y1)).save(out.replace('.png', '-crop.png'))
print(out)

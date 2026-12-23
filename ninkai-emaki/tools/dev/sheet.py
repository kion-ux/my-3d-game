#!/usr/bin/env python3
"""スクリーンショットを1枚のコンタクトシートにまとめる。

usage: sheet.py -o out.png [--cols 4] [--width 480] [--crop x,y,w,h] a.png b.png ...
"""
import argparse
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont

p = argparse.ArgumentParser()
p.add_argument('files', nargs='+')
p.add_argument('-o', '--out', required=True)
p.add_argument('--cols', type=int, default=4)
p.add_argument('--width', type=int, default=480)
p.add_argument('--crop')
p.add_argument('--nolabel', action='store_true')
a = p.parse_args()
font = ImageFont.truetype('/usr/share/fonts/opentype/ipafont-gothic/ipag.ttf', 14)
ims = []
for f in a.files:
    im = Image.open(f).convert('RGB')
    if a.crop:
        x, y, w, h = map(int, a.crop.split(','))
        im = im.crop((x, y, x + w, y + h))
    h = round(im.height * a.width / im.width)
    im = im.resize((a.width, h), Image.LANCZOS if a.width < im.width else Image.NEAREST)
    if not a.nolabel:
        d = ImageDraw.Draw(im)
        label = Path(f).stem
        d.rectangle([0, 0, d.textlength(label, font=font) + 8, 18], fill=(0, 0, 0))
        d.text((4, 2), label, fill=(255, 230, 90), font=font)
    ims.append(im)
rows = [ims[i:i + a.cols] for i in range(0, len(ims), a.cols)]
H = [max(i.height for i in r) for r in rows]
sheet = Image.new('RGB', (a.cols * a.width, sum(H)), (20, 20, 20))
y = 0
for r, h in zip(rows, H):
    for i, im in enumerate(r):
        sheet.paste(im, (i * a.width, y))
    y += h
sheet.save(a.out)
print(a.out, sheet.size)

#!/usr/bin/env python3
"""Draws the launcher icon (original artwork: a shattered rune sigil) as a 192x192 PNG. Usage: make-icon.py <out.png>"""
import math
import sys

from PIL import Image, ImageDraw, ImageFilter

S = 192
SS = 4                     # supersampling
W = S * SS


def main(out):
    img = Image.new('RGBA', (W, W), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    # rounded dark plate with a violet-to-midnight gradient
    plate = Image.new('RGBA', (W, W), (0, 0, 0, 0))
    pd = ImageDraw.Draw(plate)
    for y in range(W):
        t = y / (W - 1)
        c = (int(46 - 30 * t), int(26 - 14 * t), int(72 - 40 * t), 255)
        pd.line([(0, y), (W, y)], fill=c)
    mask = Image.new('L', (W, W), 0)
    ImageDraw.Draw(mask).rounded_rectangle([0, 0, W - 1, W - 1], radius=int(W * 0.22), fill=255)
    img.paste(plate, (0, 0), mask)

    cx = cy = W / 2
    gold = (242, 196, 109, 255)
    glow = Image.new('RGBA', (W, W), (0, 0, 0, 0))
    gd = ImageDraw.Draw(glow)
    # outer rune ring
    r1 = W * 0.36
    gd.ellipse([cx - r1, cy - r1, cx + r1, cy + r1], outline=gold, width=int(W * 0.022))
    r2 = W * 0.29
    gd.ellipse([cx - r2, cy - r2, cx + r2, cy + r2], outline=(242, 196, 109, 150), width=int(W * 0.01))
    # rune ticks between the rings
    for i in range(24):
        a = i / 24 * math.tau
        p0 = (cx + math.cos(a) * r2 * 1.04, cy + math.sin(a) * r2 * 1.04)
        p1 = (cx + math.cos(a) * r1 * 0.95, cy + math.sin(a) * r1 * 0.95)
        gd.line([p0, p1], fill=(242, 196, 109, 200 if i % 3 == 0 else 110), width=int(W * 0.008))
    # five-point star, split by a diagonal fracture
    pts = []
    for i in range(5):
        a = -math.pi / 2 + i * 2 * math.tau / 5
        pts.append((cx + math.cos(a) * r2 * 0.92, cy + math.sin(a) * r2 * 0.92))
    gd.line(pts + [pts[0]], fill=(255, 226, 160, 255), width=int(W * 0.018), joint='curve')
    glow_blur = glow.filter(ImageFilter.GaussianBlur(W * 0.02))
    img = Image.alpha_composite(img, glow_blur)
    img = Image.alpha_composite(img, glow)
    # the fracture: a bright diagonal cut, the lower half shifted
    cut = Image.new('RGBA', (W, W), (0, 0, 0, 0))
    cdw = ImageDraw.Draw(cut)
    cdw.line([(W * 0.18, W * 0.8), (W * 0.82, W * 0.2)], fill=(150, 220, 255, 255), width=int(W * 0.03))
    cut_blur = cut.filter(ImageFilter.GaussianBlur(W * 0.025))
    img = Image.alpha_composite(img, cut_blur)
    img = Image.alpha_composite(img, cut)
    # keep everything inside the rounded plate
    clipped = Image.new('RGBA', (W, W), (0, 0, 0, 0))
    clipped.paste(img, (0, 0), mask)
    clipped.resize((S, S), Image.LANCZOS).save(out)


if __name__ == '__main__':
    main(sys.argv[1])
